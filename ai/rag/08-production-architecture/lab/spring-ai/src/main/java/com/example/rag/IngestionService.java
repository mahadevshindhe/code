package com.example.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Spring AI ETL pipeline: DocumentReader (extract) -> TextSplitter (transform) -> VectorStore (load).
 * Attaches source + ACL groups as metadata so retrieval can filter per user.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

    private final VectorStore vectorStore;
    private final Path documentsDir;
    private final Map<String, List<String>> acl;

    public IngestionService(VectorStore vectorStore,
                            @Value("${rag.documents-dir}") Path documentsDir,
                            @Value("${rag.acl-file}") Path aclFile,
                            ObjectMapper mapper) throws IOException {
        this.vectorStore = vectorStore;
        this.documentsDir = documentsDir;
        this.acl = mapper.readValue(aclFile.toFile(), new TypeReference<>() {});
    }

    public int ingestAll() throws IOException {
        var splitter = new TokenTextSplitter(512, 100, 5, 10_000, true);
        int chunks = 0;
        try (Stream<Path> files = Files.list(documentsDir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                List<String> groups = acl.getOrDefault(name, List.of()); // no ACL entry = nobody can read it
                List<Document> docs = new TikaDocumentReader(new FileSystemResource(file)).get().stream()
                        .map(d -> new Document(d.getText(), Map.of("source", name, "groups", groups)))
                        .toList();
                List<Document> split = splitter.apply(docs);
                // shortcut: always appends; re-running duplicates chunks. Delete by source filter first, or
                // use deterministic ids (hash of source+chunk index) once you need incremental re-indexing.
                vectorStore.add(split);
                chunks += split.size();
                log.info("ingested {} -> {} chunks, groups={}", name, split.size(), groups);
            }
        }
        return chunks;
    }
}
