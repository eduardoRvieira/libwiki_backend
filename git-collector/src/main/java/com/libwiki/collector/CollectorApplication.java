package com.libwiki.collector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.eclipse.jgit.api.Git;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public class CollectorApplication {

    // Pode ser sobrescrita pela variável de ambiente LWB_API_URL
    private static final String DEFAULT_API_URL =
            "https://huzb4olti1.execute-api.us-east-1.amazonaws.com/ingest";

    // Usado quando nenhum argumento é passado
    private static final String DEFAULT_REPO_URL =
            "https://github.com/spring-projects/spring-petclinic.git";

    private static final int BATCH_SIZE = 50;

    public static void main(String[] args) throws Exception {

        String apiUrl = System.getenv().getOrDefault("LWB_API_URL", DEFAULT_API_URL);
        String repoUrl = args.length > 0 ? args[0] : DEFAULT_REPO_URL;

        // https://github.com/dono/repo.git  ->  dono/repo
        // (é o formato que o backend espera para montar o link do commit)
        String repoName = repoUrl.trim()
                .replaceAll("/+$", "")
                .replaceAll("\\.git$", "")
                .replaceAll("^.*github\\.com[:/]", "");

        Path tmp = Files.createTempDirectory("lwb-clone");

        try {
            System.out.println("Clonando " + repoUrl + " ...");
            try (Git ignored = Git.cloneRepository()
                    .setURI(repoUrl)
                    .setDirectory(tmp.toFile())
                    .call()) {
                // só precisa clonar; a coleta abre o repo em seguida
            }

            GitCollector collector = new GitCollector();

            // 1. Coleta os commits
            List<GitCommitData> commits = collector.collect(tmp.toString(), repoName);

            System.out.println("Repositório: " + repoName);
            System.out.println("Total coletado: " + commits.size());

            if (commits.isEmpty()) {
                System.out.println("Nenhum commit encontrado.");
                return;
            }

            // 2. Configura o JSON
            ObjectMapper mapper = new ObjectMapper();
            mapper.registerModule(new JavaTimeModule());
            mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

            // 3. Configura o cliente HTTP
            HttpClient client = HttpClient.newHttpClient();

            int totalProcessed = 0;
            int batchNumber = 1;

            // 4. Divide e envia os commits em lotes
            for (int start = 0; start < commits.size(); start += BATCH_SIZE) {

                int end = Math.min(start + BATCH_SIZE, commits.size());
                List<GitCommitData> batch = commits.subList(start, end);

                System.out.println("\nEnviando lote " + batchNumber
                        + " (" + batch.size() + " commits)...");

                String json = mapper.writeValueAsString(batch);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(apiUrl))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json))
                        .build();

                HttpResponse<String> response = client.send(
                        request,
                        HttpResponse.BodyHandlers.ofString()
                );

                System.out.println("Status HTTP: " + response.statusCode());
                System.out.println("Resposta: " + response.body());

                // Interrompe se algum lote falhar
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new RuntimeException("Falha no lote " + batchNumber);
                }

                totalProcessed += batch.size();
                batchNumber++;
            }

            System.out.println("\n==================================");
            System.out.println("COLETA E ENVIO FINALIZADOS");
            System.out.println("Total coletado: " + commits.size());
            System.out.println("Total enviado: " + totalProcessed);
            System.out.println("Total de lotes: " + (batchNumber - 1));
            System.out.println("==================================");

        } finally {
            deleteRecursively(tmp);
        }
    }

    // Apaga o clone temporário (arquivos do .git podem ser somente leitura no Windows)
    private static void deleteRecursively(Path dir) {
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                p.toFile().setWritable(true);
                p.toFile().delete();
            });
        } catch (IOException e) {
            System.out.println("Aviso: não consegui apagar a pasta temporária " + dir);
        }
    }
}