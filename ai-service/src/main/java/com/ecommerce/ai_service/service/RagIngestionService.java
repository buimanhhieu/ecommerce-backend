package com.ecommerce.ai_service.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class RagIngestionService {

    private final VectorStore vectorStore;
    private final StringRedisTemplate redisTemplate;

    // Bump this version string whenever zora-knowledge.md is updated
    private static final String VERSION = "v1";
    private static final String FLAG_KEY = "rag:ingested:" + VERSION;

    @PostConstruct
    public void ingest() {
        if (Boolean.TRUE.equals(redisTemplate.hasKey(FLAG_KEY))) {
            log.info("[RAG] Knowledge base already ingested ({}), skipping.", VERSION);
            return;
        }
        try {
            List<Document> docs = loadDocuments();
            vectorStore.add(docs);
            redisTemplate.opsForValue().set(FLAG_KEY, "true");
            log.info("[RAG] Ingested {} chunks into vector store ({}).", docs.size(), VERSION);
        } catch (Exception e) {
            log.error("[RAG] Ingestion failed: {}", e.getMessage(), e);
        }
    }

    private List<Document> loadDocuments() throws Exception {
        ClassPathResource resource = new ClassPathResource("rag/zora-knowledge.md");
        String content;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            content = reader.lines().collect(Collectors.joining("\n"));
        }
        return splitByHeading(content);
    }

    private List<Document> splitByHeading(String content) {
        List<Document> docs = new ArrayList<>();
        String[] sections = content.split("(?m)(?=^## )");
        for (String section : sections) {
            String trimmed = section.trim();
            if (trimmed.isEmpty()) continue;
            String[] lines = trimmed.split("\n", 2);
            String heading = lines[0].replaceFirst("^#{1,3}\\s*", "").trim();
            String body = lines.length > 1 ? lines[1].trim() : "";
            if (!body.isEmpty()) {
                docs.add(new Document(heading + "\n" + body,
                        Map.of("source", "zora-knowledge", "heading", heading)));
            }
        }
        return docs;
    }
}
