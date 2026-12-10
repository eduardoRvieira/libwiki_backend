
package com.libwiki.libwiki_backend.controller;

import com.libwiki.libwiki_backend.dto.ingestion.CommitIngestionRequest;
import com.libwiki.libwiki_backend.service.IngestionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ingest")
public class IngestionController {

    private final IngestionService ingestionService;

    public IngestionController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping
    public ResponseEntity<String> ingest(
            @Valid @RequestBody List<@Valid CommitIngestionRequest> requests
    ) {

        int processed = ingestionService.ingest(requests);

        return ResponseEntity.ok(
                processed + " commits processados com sucesso."
        );
    }
}
