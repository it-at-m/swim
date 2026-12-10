package de.muenchen.oss.swim.dms.application.usecase.helper;

import static de.muenchen.oss.swim.dms.TestConstants.BUCKET;
import static de.muenchen.oss.swim.dms.TestConstants.DUMMY_STREAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import de.muenchen.oss.swim.dms.TestConstants;
import de.muenchen.oss.swim.dms.configuration.SwimDmsProperties;
import de.muenchen.oss.swim.dms.domain.model.DmsContentObjectRequest;
import de.muenchen.oss.swim.dms.domain.model.DmsIncomingRequest;
import de.muenchen.oss.swim.dms.domain.model.LoadedFile;
import de.muenchen.oss.swim.dms.domain.model.UseCase;
import de.muenchen.oss.swim.dms.domain.model.UseCaseContentObject;
import de.muenchen.oss.swim.dms.domain.model.UseCaseIncoming;
import de.muenchen.oss.swim.libs.handlercore.domain.exception.MetadataException;
import de.muenchen.oss.swim.libs.handlercore.domain.helper.PatternHelper;
import de.muenchen.oss.swim.libs.handlercore.domain.model.FileReference;
import de.muenchen.oss.swim.libs.handlercore.domain.model.Metadata;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(
        classes = { SwimDmsProperties.class, PatternHelper.class, RequestResolverHelper.class }
)
@EnableConfigurationProperties
@ExtendWith(MockitoExtension.class)
@ActiveProfiles(TestConstants.SPRING_TEST_PROFILE)
class RequestResolverHelperTest {
    private static final String DOCUMENT_PDF = "document.pdf";
    private static final String FIRST_FILE_PDF = "first-file.pdf";
    private static final String SECOND_FILE_PDF = "second-file.pdf";
    private static final String LEADING_FILE_PDF = "leading-file.pdf";
    private static final String METADATA_FILE_PRIORITY_KEY = "all_prio";
    private static final String INCOMING_NAME_PATTERN = "s/^(.+)-file$/${1}/";

    @Autowired
    private RequestResolverHelper requestResolverHelper;

    @Test
    void testResolveContentObjectParameters_usesOriginalFilenameWhenNoPattern() {
        final UseCase useCase = new UseCase();
        final FileReference file = new FileReference(BUCKET, "folder/source-file.pdf");

        final DmsContentObjectRequest response = requestResolverHelper.resolveContentObjectParameters(new LoadedFile(file, DUMMY_STREAM, null), useCase);

        assertEquals("source-file.pdf", response.name());
        assertNull(response.subject());
        assertSame(DUMMY_STREAM, response.inputStream());
    }

    @Test
    void testResolveContentObjectParameters_appliesFilenameOverwritePattern() {
        final UseCase useCase = new UseCase();
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setFilenameOverwritePattern("s/^(.+)-(.+)$/${2}-${1}/");
        useCase.setContentObject(contentObject);
        final FileReference file = new FileReference(BUCKET, "first-second.txt");

        final DmsContentObjectRequest response = requestResolverHelper.resolveContentObjectParameters(new LoadedFile(file, DUMMY_STREAM, null), useCase);

        assertEquals("second-first.txt", response.name());
        assertNull(response.subject());
    }

    @Test
    void testResolveContentObjectParameters_appliesSubjectPattern() {
        final UseCase useCase = new UseCase();
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setSubjectPattern("s/^(.+)-(.+)$/${1}/");
        useCase.setContentObject(contentObject);
        final FileReference file = new FileReference(BUCKET, "subject-rest.pdf");

        final DmsContentObjectRequest response = requestResolverHelper.resolveContentObjectParameters(new LoadedFile(file, DUMMY_STREAM, null), useCase);

        assertEquals("subject-rest.pdf", response.name());
        assertEquals("subject", response.subject());
    }

    @Test
    void testResolveIncomingParameters_usesContentObjectNameWithoutExtensionWhenNoPattern() throws MetadataException {
        final UseCase useCase = new UseCase();
        final FileReference file = new FileReference(BUCKET, "original-file.pdf");
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setFilenameOverwritePattern("s/.+/overwritten-name/");
        useCase.setContentObject(contentObject);

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, null)), useCase);

        assertEquals("overwritten-name", response.name());
        assertNull(response.subject());
    }

    @Test
    void testResolveIncomingParameters_appliesIncomingNamePattern() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern("s/^(.+)-(.+)$/${2}/");
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, "prefix-target.pdf");
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setFilenameOverwritePattern("s/.+/fallback/");
        useCase.setContentObject(contentObject);

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, null)), useCase);

        assertEquals("target", response.name());
        assertNull(response.subject());
    }

    @Test
    void testResolveIncomingParameters_appliesIncomingSubjectPattern() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingSubjectPattern("s/^(.+)-(.+)$/${1}/");
        incoming.setMetadataSubject(true);
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, "subject-rest.pdf");
        final Metadata metadata = new Metadata(null, Map.of("FdE_Key", "metadata subject"));
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setFilenameOverwritePattern("s/.+/fallback/");
        useCase.setContentObject(contentObject);

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, metadata)), useCase);

        assertEquals("fallback", response.name());
        assertEquals("subject", response.subject());
    }

    @Test
    void testResolveIncomingParameters_appliesDocumentremarksPattern() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setDocumentremarksPattern("s/^(.+)-(.+)$/${2}/");
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, "remarks-value.pdf");
        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, null)), useCase);

        assertEquals("value", response.documentremarks());
    }

    @Test
    void testResolveIncomingParameters_buildsSubjectFromMetadata() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setMetadataSubject(true);
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, DOCUMENT_PDF);
        final Metadata metadata = new Metadata(null, Map.of(
                "FdE_Key_2", "Value 2",
                "Ignored", "Ignored value",
                "FdE_Key_1", "Value 1"));
        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, metadata)), useCase);

        assertEquals("document", response.name());
        assertEquals("Value 1 (Key_1)\nValue 2 (Key_2)", response.subject());
    }

    @Test
    void testResolveIncomingParameters_requiresMetadataForMetadataSubject() {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setMetadataSubject(true);
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, DOCUMENT_PDF);
        final MetadataException exception = assertThrows(MetadataException.class,
                () -> requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, null)), useCase));

        assertEquals("Metadata is required", exception.getMessage());
    }

    @Test
    void testResolveIncomingParameters_emptyPatternResult() throws MetadataException {
        // setup
        final UseCase useCase = new UseCase();
        final UseCaseIncoming useCaseIncoming = new UseCaseIncoming();
        useCaseIncoming.setIncomingNamePattern("s/^(.+)-(.*)$/${2}/");
        useCase.setIncoming(useCaseIncoming);
        final FileReference file = new FileReference(BUCKET, "test-asd.txt");
        final FileReference fileEmpty = new FileReference(BUCKET, "test-.txt");
        final Metadata metadata = new Metadata(null, Map.of());
        // call
        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, metadata)), useCase);
        final DmsIncomingRequest responseEmpty = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(fileEmpty, DUMMY_STREAM, metadata)),
                useCase);
        // test
        assertEquals("asd", response.name());
        assertEquals("test-", responseEmpty.name());
    }

    @Test
    void testResolveIncomingParameters_usesResolvedContentObjectNameWhenPatternResultIsBlank() throws MetadataException {
        // setup
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern("s/^(.+)-(.*)$/${2}/");
        useCase.setIncoming(incoming);
        final FileReference file = new FileReference(BUCKET, "original-.pdf");
        final UseCaseContentObject contentObject = new UseCaseContentObject();
        contentObject.setFilenameOverwritePattern("s/.+/resolved-name/");
        useCase.setContentObject(contentObject);
        // call
        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(new LoadedFile(file, DUMMY_STREAM, null)), useCase);
        // test
        assertEquals("resolved-name", response.name());
    }

    @Test
    void testResolveIncomingParameters_usesLowestPriorityFileAndPreservesContentObjectOrder() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern(INCOMING_NAME_PATTERN);
        incoming.setMetadataSubject(true);
        incoming.setDocumentremarksPattern("s/^(.+)-file$/${1}/");
        useCase.setIncoming(incoming);
        final LoadedFile firstFile = new LoadedFile(
                new FileReference(BUCKET, FIRST_FILE_PDF), DUMMY_STREAM,
                new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "2", "FdE_Subject", "First subject")));
        final LoadedFile leadingFile = new LoadedFile(
                new FileReference(BUCKET, LEADING_FILE_PDF), DUMMY_STREAM,
                new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "1", "FdE_Subject", "Leading subject")));

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(firstFile, leadingFile), useCase);

        assertEquals("leading", response.name());
        assertEquals("Leading subject (Subject)", response.subject());
        assertEquals("leading", response.documentremarks());
        assertEquals(List.of(FIRST_FILE_PDF, LEADING_FILE_PDF),
                response.contentObjectRequests().stream().map(DmsContentObjectRequest::name).toList());
        assertSame(DUMMY_STREAM, response.contentObjectRequests().getFirst().inputStream());
        assertSame(DUMMY_STREAM, response.contentObjectRequests().getLast().inputStream());
    }

    @Test
    void testResolveIncomingParameters_usesFirstFileWhenPrioritiesAreMissing() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern(INCOMING_NAME_PATTERN);
        useCase.setIncoming(incoming);
        final LoadedFile firstFile = new LoadedFile(new FileReference(BUCKET, FIRST_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of()));
        final LoadedFile secondFile = new LoadedFile(new FileReference(BUCKET, SECOND_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of()));

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(firstFile, secondFile), useCase);

        assertEquals("first", response.name());
        assertEquals(List.of(FIRST_FILE_PDF, SECOND_FILE_PDF),
                response.contentObjectRequests().stream().map(DmsContentObjectRequest::name).toList());
    }

    @Test
    void testResolveIncomingParameters_usesNumberedPriorityWhenAnotherPriorityIsEmpty() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern(INCOMING_NAME_PATTERN);
        useCase.setIncoming(incoming);
        final LoadedFile emptyPriorityFile = new LoadedFile(
                new FileReference(BUCKET, FIRST_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "")));
        final LoadedFile numberedPriorityFile = new LoadedFile(
                new FileReference(BUCKET, SECOND_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "1")));

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(emptyPriorityFile, numberedPriorityFile), useCase);

        assertEquals("second", response.name());
    }

    @Test
    void testResolveIncomingParameters_usesFirstFileWhenAllPrioritiesAreEmpty() throws MetadataException {
        final UseCase useCase = new UseCase();
        final UseCaseIncoming incoming = new UseCaseIncoming();
        incoming.setIncomingNamePattern(INCOMING_NAME_PATTERN);
        useCase.setIncoming(incoming);
        final LoadedFile firstFile = new LoadedFile(
                new FileReference(BUCKET, FIRST_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "")));
        final LoadedFile secondFile = new LoadedFile(
                new FileReference(BUCKET, SECOND_FILE_PDF), DUMMY_STREAM, new Metadata(null, Map.of(METADATA_FILE_PRIORITY_KEY, "")));

        final DmsIncomingRequest response = requestResolverHelper.resolveIncomingParameters(List.of(firstFile, secondFile), useCase);

        assertEquals("first", response.name());
    }

}
