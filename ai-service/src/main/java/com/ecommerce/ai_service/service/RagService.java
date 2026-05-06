package com.ecommerce.ai_service.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Slf4j
public class RagService {

    private static final int MAX_CHUNKS = 3;
    private static final Set<String> STOP_WORDS = Set.of(
            "của", "và", "là", "có", "được", "cho", "với", "trong", "không",
            "để", "tôi", "bạn", "một", "các", "này", "đó", "như", "thế",
            "nào", "hay", "hoặc", "nhưng", "vì", "khi", "từ", "đến", "trên",
            "vào", "ra", "đi", "về", "thì", "mà", "nên", "cần", "muốn",
            "the", "is", "are", "a", "an", "of", "in", "to", "for"
    );

    private record Chunk(String heading, String content) {}

    private final List<Chunk> chunks = new ArrayList<>();

    @PostConstruct
    public void load() {
        try {
            ClassPathResource resource = new ClassPathResource("rag/zora-knowledge.md");
            String raw;
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
                raw = reader.lines().collect(Collectors.joining("\n"));
            }
            parseChunks(raw);
            log.info("[RAG] Loaded {} chunks from zora-knowledge.md", chunks.size());
        } catch (Exception e) {
            log.warn("[RAG] Failed to load knowledge file: {}", e.getMessage());
        }
    }

    // Split markdown by ## headings into chunks
    private void parseChunks(String content) {
        String[] sections = content.split("(?m)(?=^## )");
        for (String section : sections) {
            String trimmed = section.trim();
            if (trimmed.isEmpty()) continue;
            String[] lines = trimmed.split("\n", 2);
            String heading = lines[0].replaceFirst("^#{1,3}\\s*", "").trim();
            String body = lines.length > 1 ? lines[1].trim() : "";
            if (!body.isEmpty()) {
                chunks.add(new Chunk(heading, body));
            }
        }
    }

    // Find top relevant chunks for a user query using keyword overlap scoring
    public String findRelevantContext(String userMessage) {
        if (chunks.isEmpty() || userMessage == null || userMessage.isBlank()) return "";

        Set<String> queryTokens = tokenize(userMessage);
        if (queryTokens.isEmpty()) return "";

        List<Map.Entry<Chunk, Long>> scored = chunks.stream()
                .map(chunk -> {
                    Set<String> chunkTokens = tokenize(chunk.heading() + " " + chunk.content());
                    long score = queryTokens.stream().filter(chunkTokens::contains).count();
                    return Map.entry(chunk, score);
                })
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<Chunk, Long>comparingByValue().reversed())
                .limit(MAX_CHUNKS)
                .toList();

        if (scored.isEmpty()) return "";

        return scored.stream()
                .map(e -> "### " + e.getKey().heading() + "\n" + e.getKey().content())
                .collect(Collectors.joining("\n\n"));
    }

    private Set<String> tokenize(String text) {
        return Arrays.stream(text.toLowerCase()
                        .replaceAll("[^a-zàáâãèéêìíòóôõùúýăđơưạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ\\s]", " ")
                        .split("\\s+"))
                .filter(w -> w.length() > 1 && !STOP_WORDS.contains(w))
                .collect(Collectors.toSet());
    }
}
