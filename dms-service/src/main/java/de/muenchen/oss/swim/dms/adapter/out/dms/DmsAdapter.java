package de.muenchen.oss.swim.dms.adapter.out.dms;

import de.muenchen.oss.eakte.v1.generated.api.ContentObjectsApi;
import de.muenchen.oss.eakte.v1.generated.api.DepositObjectsApi;
import de.muenchen.oss.eakte.v1.generated.api.IncomingFromInboxApi;
import de.muenchen.oss.eakte.v1.generated.api.IncomingsApi;
import de.muenchen.oss.eakte.v1.generated.api.ObjectAndImportToInboxApi;
import de.muenchen.oss.eakte.v1.generated.api.ProcedureObjectsApi;
import de.muenchen.oss.eakte.v1.generated.api.ProceduresApi;
import de.muenchen.oss.eakte.v1.generated.api.SearchObjNamesApi;
import de.muenchen.oss.eakte.v1.generated.api.SubjectAreasApi;
import de.muenchen.oss.eakte.v1.generated.model.CreateContentObjectAnfrageDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateContentObjectAntwortDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateIncomingAntwortDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateIncomingBasisAnfrageDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateIncomingFromInboxRequestDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateObjectAndImportToInboxDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateObjectAndImportToInboxResponseDTO;
import de.muenchen.oss.eakte.v1.generated.model.CreateProcedureDTO;
import de.muenchen.oss.eakte.v1.generated.model.DmsObjektResponse;
import de.muenchen.oss.eakte.v1.generated.model.Objektreferenz;
import de.muenchen.oss.eakte.v1.generated.model.ReadProcedureObjectsAntwortDTO;
import de.muenchen.oss.eakte.v1.generated.model.ReadProcedureResponseDTO;
import de.muenchen.oss.eakte.v1.generated.model.ReadSubjectAreaObjectsAntwortDTO;
import de.muenchen.oss.eakte.v1.generated.model.SearchObjNameAnfrageDTO;
import de.muenchen.oss.eakte.v1.generated.model.SearchObjNameAntwortDTO;
import de.muenchen.oss.eakte.v1.generated.model.SearchProcedureRequestDTO;
import de.muenchen.oss.eakte.v1.generated.model.SearchProcedureResponseDTO;
import de.muenchen.oss.eakte.v1.generated.model.UpdateIncomingAnfrageDTO;
import de.muenchen.oss.eakte.v1.generated.model.UpdateIncomingAntwortDTO;
import de.muenchen.oss.swim.dms.application.port.out.DmsOutPort;
import de.muenchen.oss.swim.dms.domain.exception.DmsException;
import de.muenchen.oss.swim.dms.domain.model.DmsContentObjectRequest;
import de.muenchen.oss.swim.dms.domain.model.DmsIncomingRequest;
import de.muenchen.oss.swim.dms.domain.model.DmsProcedureRequest;
import de.muenchen.oss.swim.dms.domain.model.DmsRequestContext;
import de.muenchen.oss.swim.dms.domain.model.DmsResourceType;
import de.muenchen.oss.swim.dms.domain.model.DmsTarget;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
@SuppressWarnings("PMD.CouplingBetweenObjects")
public class DmsAdapter implements DmsOutPort {
    private final DmsErrorHandler errorHandler;
    private final DmsProperties dmsProperties;
    private final ObjectAndImportToInboxApi objectAndImportToInboxApi;
    private final IncomingFromInboxApi incomingFromInboxApi;
    private final IncomingsApi incomingsApi;
    private final ProceduresApi proceduresApi;
    private final ProcedureObjectsApi procedureObjectsApi;
    private final ContentObjectsApi contentObjectsApi;
    private final SearchObjNamesApi searchObjNamesApi;
    private final DepositObjectsApi depositObjectsApi;
    private final SubjectAreasApi subjectAreasApi;

    private static final String DMS_APPLICATION = "SWIM";
    private static final String DMS_OBJECT_TYPE_INBOX = "FSCVGOV@1.1001:Inbox";
    private static final String DMS_OBJECT_TYPE_PROCEDURE = "DEPRECONFIG@15.1001:Procedure";
    private static final Map<DmsResourceType, String> DMS_OBJECT_TYPE_MAPPING = Map.of(
            DmsResourceType.PROCEDURE, DMS_OBJECT_TYPE_PROCEDURE,
            DmsResourceType.INBOX, DMS_OBJECT_TYPE_INBOX);

    @Override
    public String createInboxContentObject(final DmsTarget dmsTarget, final DmsContentObjectRequest contentObjectRequest) {
        log.debug("Putting ContentObject {} in inbox {}", contentObjectRequest.name(), dmsTarget);
        final CreateObjectAndImportToInboxDTO request = new CreateObjectAndImportToInboxDTO();
        request.setObjaddress(dmsTarget.getCoo());
        if (StringUtils.isNotBlank(contentObjectRequest.subject())) {
            request.setFilesubj(List.of(List.of(contentObjectRequest.subject())));
        }
        final Resource file = new NamedInputStreamResource(contentObjectRequest.name(), contentObjectRequest.inputStream());
        final CreateObjectAndImportToInboxResponseDTO response = errorHandler.handleError(() -> objectAndImportToInboxApi.createObjectAndImportToInbox(
                dmsTarget.getUsername(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition(),
                List.of(file)));
        if (response != null && response.getListcontents() != null && response.getListcontents().size() == 1) {
            final String coo = response.getListcontents().getFirst().getObjaddress();
            log.info("Created new ContentObject {} in Inbox {}", coo, dmsTarget);
            return coo;
        } else {
            throw new DmsException("Invalid response while creating ContentObject in Inbox");
        }
    }

    @Override
    public String createInboxIncoming(final DmsTarget dmsTarget, final DmsIncomingRequest incomingRequest) {
        log.debug("Putting Incoming {} in inbox {}", incomingRequest.name(), dmsTarget);
        final List<DmsContentObjectRequest> contentObjectRequests = incomingRequest.contentObjectRequests();
        // create ContentObject
        final DmsContentObjectRequest firstContentObject = contentObjectRequests.getFirst();
        final String contentObjectCoo = this.createInboxContentObject(dmsTarget, firstContentObject);
        // create Incoming from existing ContentObject
        final CreateIncomingFromInboxRequestDTO request = new CreateIncomingFromInboxRequestDTO();
        request.inboxid(dmsTarget.getCoo());
        request.contentid(contentObjectCoo);
        request.shortname(incomingRequest.name());
        request.filesubj(incomingRequest.subject());
        final String coo;
        final DmsObjektResponse response = errorHandler.handleError(() -> incomingFromInboxApi.createIncomingFromInbox(
                dmsTarget.getUsername(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null) {
            coo = response.getObjid();
            log.info("Created new Incoming {} in Inbox {}", coo, dmsTarget);
        } else {
            throw new DmsException("Response null while creating Incoming in Inbox");
        }
        // add additional ContentObjects to Incoming
        if (incomingRequest.contentObjectRequests().size() > 1) {
            final DmsTarget incomingTarget = new DmsTarget(coo, dmsTarget);
            final List<DmsContentObjectRequest> otherContentObjects = contentObjectRequests.subList(1, contentObjectRequests.size());
            try {
                this.addContentObjectsToIncoming(incomingTarget, otherContentObjects);
            } catch (final DmsException e) {
                log.error("Incoming {} created but failed to add {} additional content objects", coo, otherContentObjects.size(), e);
                throw e;
            }
        }
        return coo;
    }

    @Override
    public String createProcedureIncoming(final DmsTarget dmsTarget, final DmsIncomingRequest incomingRequest) {
        log.debug("Putting Incoming {} in Procedure {}", incomingRequest.name(), dmsTarget);
        final CreateIncomingBasisAnfrageDTO request = new CreateIncomingBasisAnfrageDTO();
        request.referrednumber(dmsTarget.getCoo());
        request.shortname(incomingRequest.name());
        request.filesubj(incomingRequest.subject());
        request.documentremarks(incomingRequest.documentremarks());
        // if ou work queue
        if (StringUtils.isBlank(dmsTarget.getCoo())) {
            request.setAccdef(dmsProperties.getOuWorkQueueAccessDefinition());
        }
        request.useou(true);
        final List<Resource> attachments = incomingRequest.contentObjectRequests().stream()
                .map(i -> new NamedInputStreamResource(i.name(), i.inputStream())).collect(Collectors.toList());
        final CreateIncomingAntwortDTO response = errorHandler.handleError(() -> incomingsApi.createIncoming(
                dmsTarget.getUsername(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition(),
                attachments));
        if (response != null) {
            final String coo = response.getObjid();
            log.info("Created new Incoming {} for {}", coo, dmsTarget);
            return coo;
        } else {
            throw new DmsException("Response null while creating Incoming in Procedure");
        }
    }

    @Override
    public void addContentObjectsToIncoming(final DmsTarget dmsTarget, final List<DmsContentObjectRequest> contentObjectRequests) {
        log.debug("Updating Incoming {} with {} files", dmsTarget, contentObjectRequests.size());
        final UpdateIncomingAnfrageDTO request = new UpdateIncomingAnfrageDTO();
        final List<Resource> attachments = contentObjectRequests.stream()
                .map(i -> new NamedInputStreamResource(i.name(), i.inputStream())).collect(Collectors.toList());
        final UpdateIncomingAntwortDTO response = errorHandler.handleError(() -> incomingsApi.updateIncoming(
                dmsTarget.getUsername(),
                dmsTarget.getCoo(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition(),
                attachments));
        if (response != null) {
            log.info("Updated Incoming {} by adding {} files", dmsTarget, contentObjectRequests.size());
        } else {
            throw new DmsException("Response null while updating incoming");
        }
    }

    @Override
    public String getProcedureName(final DmsTarget dmsTarget) {
        final ReadProcedureResponseDTO response = errorHandler.handleError(() -> proceduresApi.readProcedure(
                dmsTarget.getUsername(),
                dmsTarget.getCoo(),
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null) {
            final String name = response.getObjname();
            log.info("Found Procedure {} for {}", name, dmsTarget);
            return name;
        } else {
            throw new DmsException("Response null while looking up procedure name");
        }
    }

    @Override
    public Optional<String> getIncomingCooByNamePrefix(final DmsTarget dmsTarget, final String incomingNamePrefix) {
        final ReadProcedureObjectsAntwortDTO response = errorHandler.handleError(() -> procedureObjectsApi.readProcedureObject(
                dmsTarget.getUsername(),
                dmsTarget.getCoo(),
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null && response.getGiobjecttype() != null) {
            final List<Objektreferenz> matchingIncomings = response.getGiobjecttype().stream().filter(
                    i -> i.getObjname() != null && i.getObjname().startsWith(incomingNamePrefix))
                    .toList();
            log.info("Found Incomings {} where name starts with '{}'", matchingIncomings, incomingNamePrefix);
            if (matchingIncomings.size() > 1) {
                log.warn("Using first of multiple matching Incomings with prefix {} for {}", incomingNamePrefix, dmsTarget);
            }
            if (matchingIncomings.isEmpty()) {
                return Optional.empty();
            }
            return Optional.ofNullable(matchingIncomings.getFirst().getObjaddress());
        } else {
            throw new DmsException("Response or content null while looking up procedure objects");
        }
    }

    @Override
    public Optional<String> getProcedureCooByName(final DmsTarget dmsTarget, final String procedureName) {
        final SearchProcedureRequestDTO request = new SearchProcedureRequestDTO();
        request.objmlname(procedureName);
        request.referrednumber(dmsTarget.getCoo());
        final SearchProcedureResponseDTO response = errorHandler.handleError(() -> proceduresApi.searchProcedure(
                dmsTarget.getUsername(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null && response.getGiobjecttype() != null) {
            final List<Objektreferenz> matchingProcedures = response.getGiobjecttype();
            log.debug("Found Procedures {} where name matches '{}'", matchingProcedures, procedureName);
            if (matchingProcedures.size() > 1) {
                log.warn("Using first of multiple matching Procedures with name {} for {}", procedureName, dmsTarget);
            }
            if (matchingProcedures.isEmpty()) {
                return Optional.empty();
            }
            final String coo = matchingProcedures.getFirst().getObjaddress();
            log.info("Found Procedure {} where name matches '{}'", coo, procedureName);
            return Optional.ofNullable(matchingProcedures.getFirst().getObjaddress());
        } else {
            throw new DmsException("Response or content null while searching for Procedures");
        }
    }

    @Override
    public String createContentObject(final DmsTarget dmsTarget, final DmsContentObjectRequest contentObjectRequest) {
        final CreateContentObjectAnfrageDTO createContentObjectAnfrageDTO = new CreateContentObjectAnfrageDTO();
        createContentObjectAnfrageDTO.referrednumber(dmsTarget.getCoo());
        final Resource file = new NamedInputStreamResource(contentObjectRequest.name(), contentObjectRequest.inputStream());
        final CreateContentObjectAntwortDTO response = errorHandler.handleError(() -> this.contentObjectsApi.createContentObject(
                dmsTarget.getUsername(),
                createContentObjectAnfrageDTO,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition(),
                // only one file allowed (api spec is wrong)
                List.of(file)));
        if (response != null) {
            final String coo = response.getObjid();
            log.info("Created new ContentObject {} for {}", coo, dmsTarget);
            return coo;
        } else {
            throw new DmsException("Response null while putting ContentObject in Procedure");
        }
    }

    @Override
    public String createFileProcedure(final DmsTarget dmsTarget, final DmsProcedureRequest procedureRequest) {
        final CreateProcedureDTO request = new CreateProcedureDTO();
        request.shortname(procedureRequest.name());
        request.referrednumber(dmsTarget.getCoo());
        final DmsObjektResponse response = errorHandler.handleError(() -> this.proceduresApi.createProcedure(
                dmsTarget.getUsername(),
                request,
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null) {
            final String coo = response.getObjid();
            log.info("Created new Procedure {} for {}", coo, dmsTarget);
            return coo;
        } else {
            throw new DmsException("Response null while creating Procedure in File");
        }
    }

    @Override
    public List<String> findObjectsByName(final DmsResourceType resourceType, final String objectName, final DmsRequestContext requestContext) {
        final SearchObjNameAnfrageDTO request = new SearchObjNameAnfrageDTO();
        request.searchstring(objectName);
        final String dmsObjectType = DMS_OBJECT_TYPE_MAPPING.get(resourceType);
        if (dmsObjectType == null) {
            throw new IllegalArgumentException(String.format("Input resource type %s couldn't be mapped to DMS resource type", resourceType.name()));
        }
        request.setObjclass(dmsObjectType);
        final SearchObjNameAntwortDTO response = errorHandler.handleError(() -> this.searchObjNamesApi.searchObjName(
                requestContext.getUsername(),
                request,
                DMS_APPLICATION,
                requestContext.getJoboe(),
                requestContext.getJobposition()));
        if (response != null && response.getGiobjecttype() != null) {
            final List<String> coos = response.getGiobjecttype().stream().map(Objektreferenz::getObjaddress).toList();
            log.info("Found following {} COOs for {}: {}", resourceType.name(), objectName, coos);
            return coos;
        } else {
            throw new DmsException("Response or object list null while searching for objects via name");
        }
    }

    @Override
    public void archiveObject(final DmsTarget dmsTarget) {
        final DmsObjektResponse response = errorHandler.handleError(() -> this.depositObjectsApi.depositObject(
                dmsTarget.getUsername(),
                dmsTarget.getCoo(),
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null) {
            log.info("Archived object {}", dmsTarget.getCoo());
        } else {
            throw new DmsException("Response null while archiving object");
        }
    }

    @Override
    public List<String> getSubjectAreaFiles(final DmsTarget dmsTarget) {
        final ReadSubjectAreaObjectsAntwortDTO response = errorHandler.handleError(() -> subjectAreasApi.readSubjectAreaObject(
                dmsTarget.getUsername(),
                dmsTarget.getCoo(),
                DMS_APPLICATION,
                dmsTarget.getJoboe(),
                dmsTarget.getJobposition()));
        if (response != null && response.getGiobjecttype() != null) {
            final List<String> coos = response.getGiobjecttype().stream().map(Objektreferenz::getObjaddress).toList();
            log.debug("Found following File COOs for SubjectArea {}: {}", dmsTarget, coos);
            return coos;
        } else {
            throw new DmsException("Response or object list null while archiving object");
        }
    }
}
