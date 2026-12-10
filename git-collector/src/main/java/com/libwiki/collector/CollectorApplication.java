
package com.libwiki.collector;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

public class CollectorApplication {

    private static final String API_URL =
            "http://localhost:8081/ingest";

    private static final int BATCH_SIZE = 50;

    public static void main(String[] args) throws Exception {

        GitCollector collector = new GitCollector();

        String repositoryPath =
                "C:\\Users\\Marcelo\\Desktop\\spring-petclinic-rest";

        // 1. Coleta os commits
        List<GitCommitData> commits =
                collector.collect(repositoryPath);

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

            List<GitCommitData> batch =
                    commits.subList(start, end);

            System.out.println("\nEnviando lote " + batchNumber
                    + " (" + batch.size() + " commits)...");

            String json = mapper.writeValueAsString(batch);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_URL))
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
            if (response.statusCode() < 200 ||
                    response.statusCode() >= 300) {

                throw new RuntimeException(
                        "Falha no lote " + batchNumber
                );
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
    }
}
