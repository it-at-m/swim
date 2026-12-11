package de.muenchen.oss.swim.dms.domain.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * Properties for creating a new Incoming.
 *
 * @param name The name of the new Incoming.
 * @param subject The subject of the new Incoming.
 * @param documentremarks The documentremarks (Hinweis) of the new Incoming.
 * @param contentObjectRequests The ContentObjects of the new Incoming.
 */
public record DmsIncomingRequest(
        @NotBlank String name,
        String subject,
        String documentremarks,
        @NotEmpty List<@Valid DmsContentObjectRequest> contentObjectRequests) {
}
