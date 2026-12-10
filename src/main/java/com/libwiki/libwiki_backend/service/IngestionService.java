
package com.libwiki.libwiki_backend.service;

import com.libwiki.libwiki_backend.dto.ingestion.CommitFileIngestionRequest;
import com.libwiki.libwiki_backend.dto.ingestion.CommitIngestionRequest;
import com.libwiki.libwiki_backend.entity.CommitFile;
import com.libwiki.libwiki_backend.entity.CommitRecord;
import com.libwiki.libwiki_backend.repository.CommitFileRepository;
import com.libwiki.libwiki_backend.repository.CommitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class IngestionService {

    private final CommitRepository commitRepository;
    private final CommitFileRepository commitFileRepository;

    public IngestionService(
            CommitRepository commitRepository,
            CommitFileRepository commitFileRepository
    ) {
        this.commitRepository = commitRepository;
        this.commitFileRepository = commitFileRepository;
    }

    @Transactional
    public int ingest(List<CommitIngestionRequest> requests) {

        int processedCommits = 0;

        for (CommitIngestionRequest request : requests) {

            // Evita registrar commits duplicados
            if (commitRepository.existsById(request.hash())) {
                continue;
            }

            // Cria o registro do commit
            CommitRecord commit = new CommitRecord(
                    request.hash(),
                    request.repository(),
                    request.author(),
                    request.date(),
                    request.message(),
                    request.ticket()
            );

            // Salva o commit primeiro
            commitRepository.save(commit);

            // Prepara os arquivos associados ao commit
            List<CommitFile> files = new ArrayList<>();

            for (CommitFileIngestionRequest fileRequest : request.files()) {

                CommitFile file = new CommitFile();

                file.setCommit(commit);
                file.setPath(fileRequest.path());
                file.setChangeType(fileRequest.changeType());
                file.setAdditions(fileRequest.additions());
                file.setDeletions(fileRequest.deletions());

                files.add(file);
            }

            // Salva os arquivos
            if (!files.isEmpty()) {
                commitFileRepository.saveAll(files);
            }

            processedCommits++;
        }

        return processedCommits;
    }
}
