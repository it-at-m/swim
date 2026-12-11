package de.muenchen.oss.swim.dms.application.usecase.helper;

import de.muenchen.oss.swim.dms.configuration.SwimDmsProperties;
import de.muenchen.oss.swim.dms.domain.model.DmsContentObjectRequest;
import de.muenchen.oss.swim.dms.domain.model.DmsIncomingRequest;
import de.muenchen.oss.swim.dms.domain.model.LoadedFile;
import de.muenchen.oss.swim.dms.domain.model.UseCase;
import de.muenchen.oss.swim.libs.handlercore.domain.exception.MetadataException;
import de.muenchen.oss.swim.libs.handlercore.domain.helper.PatternHelper;
import de.muenchen.oss.swim.libs.handlercore.domain.model.FileReference;
import de.muenchen.oss.swim.libs.handlercore.domain.model.Metadata;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class RequestResolverHelper {
    private final SwimDmsProperties swimDmsProperties;
    private final PatternHelper patternHelper;

    /**
     * Build subject from metadata file.
     *
     * @param metadata Parsed metadata file.
     * @return Constructed subject.
     */
    protected String subjectFromMetadata(final Metadata metadata) throws MetadataException {
        // validate metadata provided
        if (metadata == null) {
            throw new MetadataException("Metadata is required");
        }
        // map index fields with prefix to subject
        final Map<String, String> indexFields = metadata.indexFields();
        return indexFields.entrySet().stream()
                // filter for prefix
                .filter(i -> i.getKey().startsWith(swimDmsProperties.getMetadataSubjectPrefix()))
                // sort
                .sorted(Map.Entry.comparingByKey())
                // build subject string
                .map(i -> String.format(
                        "%s (%s)",
                        i.getValue(),
                        i.getKey().replaceFirst("^" + Pattern.quote(swimDmsProperties.getMetadataSubjectPrefix()), "")))
                .collect(Collectors.joining("\n"));
    }

    /**
     * Resolve parameters for new ContentObject.
     *
     * @param file The file to resolve the values for.
     * @param useCase The use case.
     * @return Resolved parameters for new ContentObject.
     */
    public DmsContentObjectRequest resolveContentObjectParameters(final LoadedFile file, final UseCase useCase) {
        final FileReference fileReference = file.fileReference();
        // resolve ContentObject name
        final String contentObjectName = String.format("%s.%s",
                this.patternHelper.applyPattern(useCase.getContentObject().getFilenameOverwritePattern(), fileReference.getFileNameWithoutExtension(),
                        file.metadata()),
                fileReference.getFileExtension());
        // resolve ContentObject subject
        final String contentObjectSubjectPattern = useCase.getContentObject().getSubjectPattern();
        final String contentObjectSubject = StringUtils.isNotBlank(contentObjectSubjectPattern)
                ? this.patternHelper.applyPattern(contentObjectSubjectPattern, fileReference.getFileNameWithoutExtension(), file.metadata())
                : null;
        return new DmsContentObjectRequest(contentObjectName, contentObjectSubject, file.content());
    }

    /**
     * Resolve parameters for new Incoming.
     *
     * @param files The files to resolve the values for.
     * @param useCase The use case.
     * @return Resolved parameters for new Incoming.
     */
    public DmsIncomingRequest resolveIncomingParameters(final List<LoadedFile> files, final UseCase useCase) throws MetadataException {
        // resolve leading file
        final LoadedFile leadingFile = findLeading(files);
        final FileReference leadingFileReference = leadingFile.fileReference();
        final Metadata leadingMetadata = leadingFile.metadata();
        // resolve all content objects
        DmsContentObjectRequest leadingDmsContentObjectRequest = null;
        final List<DmsContentObjectRequest> contentObjectRequests = new ArrayList<>();
        for (final LoadedFile loadedFile : files) {
            final DmsContentObjectRequest contentObjectRequest = resolveContentObjectParameters(loadedFile, useCase);
            contentObjectRequests.add(contentObjectRequest);
            if (leadingDmsContentObjectRequest == null && loadedFile.fileReference().equals(leadingFile.fileReference())) {
                leadingDmsContentObjectRequest = contentObjectRequest;
            }
        }
        if (leadingDmsContentObjectRequest == null) {
            throw new IllegalStateException("There must be a ContentObject for the leading file");
        }
        // resolve name for Incoming
        final String incomingName = resolveIncomingName(useCase, leadingDmsContentObjectRequest, leadingFileReference, leadingMetadata);
        // resolve subject for Incoming
        final String incomingSubject = resolveIncomingSubject(useCase, leadingFileReference, leadingMetadata);
        // resolve documentremarks for Incoming
        final String documentremarks = resolveIncomingDocumentremarks(useCase, leadingFileReference, leadingMetadata);
        return new DmsIncomingRequest(incomingName, incomingSubject, documentremarks, contentObjectRequests);
    }

    private String resolveIncomingName(final UseCase useCase, final DmsContentObjectRequest leadingDmsContentObjectRequest,
            final FileReference leadingFileReference, final Metadata leadingMetadata) {
        final String incomingName;
        if (StringUtils.isBlank(useCase.getIncoming().getIncomingNamePattern())) {
            // use resolved ContentObject name (filename) if no pattern for Incoming name is defined
            // resolved in this case means the UseCase#filenameOverwritePattern is applied first
            // extension is removed
            incomingName = leadingDmsContentObjectRequest.getNameWithoutExtension();
        } else {
            // else apply pattern to original filename
            final String patternIncomingName = this.patternHelper.applyPattern(useCase.getIncoming().getIncomingNamePattern(),
                    leadingFileReference.getFileNameWithoutExtension(), leadingMetadata);
            incomingName = StringUtils.isNotBlank(patternIncomingName) ? patternIncomingName :
            // fallback to default if empty name via pattern
                    leadingDmsContentObjectRequest.getNameWithoutExtension();
        }
        return incomingName;
    }

    private @Nullable
    String resolveIncomingSubject(final UseCase useCase, final FileReference leadingFileReference, final Metadata leadingMetadata) throws MetadataException {
        final String incomingSubject;
        if (StringUtils.isNotBlank(useCase.getIncoming().getIncomingSubjectPattern())) {
            incomingSubject = this.patternHelper.applyPattern(useCase.getIncoming().getIncomingSubjectPattern(),
                    leadingFileReference.getFileNameWithoutExtension(), leadingMetadata);
        } else if (useCase.getIncoming().isMetadataSubject()) {
            incomingSubject = this.subjectFromMetadata(leadingMetadata);
        } else {
            incomingSubject = null;
        }
        return incomingSubject;
    }

    private @Nullable
    String resolveIncomingDocumentremarks(final UseCase useCase, final FileReference leadingFileReference, final Metadata leadingMetadata) {
        final String documentremarks;
        if (StringUtils.isNotBlank(useCase.getIncoming().getDocumentremarksPattern())) {
            documentremarks = this.patternHelper.applyPattern(useCase.getIncoming().getDocumentremarksPattern(),
                    leadingFileReference.getFileNameWithoutExtension(), leadingMetadata);
        } else {
            documentremarks = null;
        }
        return documentremarks;
    }

    private LoadedFile findLeading(final List<LoadedFile> files) {
        final LoadedFile leadingFile = files.stream().min(Comparator.comparing(
                lf -> {
                    if (lf.metadata() == null) {
                        return null;
                    }
                    final String prio = lf.metadata().indexFields().get(swimDmsProperties.getMetadataFilePriorityKey());
                    if (prio == null || prio.isBlank()) {
                        return null;
                    }
                    try {
                        return Integer.valueOf(prio.trim());
                    } catch (final NumberFormatException e) {
                        throw new IllegalStateException(
                                String.format("Illegal value '%s' for prio IndexField '%s'", prio, swimDmsProperties.getMetadataFilePriorityKey()), e);
                    }
                },
                Comparator.nullsLast(Comparator.naturalOrder())))
                .orElseThrow(() -> new IllegalStateException("There should always be a leading file"));
        if (!leadingFile.fileReference().equals(files.getFirst().fileReference())) {
            log.info("Custom leading file: {}", leadingFile.fileReference());
        }
        return leadingFile;
    }
}
