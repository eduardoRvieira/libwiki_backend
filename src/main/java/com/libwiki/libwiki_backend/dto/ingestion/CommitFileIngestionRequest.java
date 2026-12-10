
package com.libwiki.libwiki_backend.dto.ingestion;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CommitFileIngestionRequest(

        @NotBlank
        String path,

        @NotBlank
        String changeType,

        @NotNull
        @PositiveOrZero
        Integer additions,

        @NotNull
        @PositiveOrZero
        Integer deletions

) {}
