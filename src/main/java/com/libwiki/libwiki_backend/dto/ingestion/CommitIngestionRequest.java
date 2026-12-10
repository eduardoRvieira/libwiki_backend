
package com.libwiki.libwiki_backend.dto.ingestion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.OffsetDateTime;
import java.util.List;

public record CommitIngestionRequest(

        @NotBlank
        String hash,

        @NotBlank
        String repository,

        @NotBlank
        String author,

        @NotNull
        OffsetDateTime date,

        @NotBlank
        String message,

        String ticket,

        @NotNull
        List<@Valid CommitFileIngestionRequest> files

) {}
