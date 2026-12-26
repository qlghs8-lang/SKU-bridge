package com.skubridge.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class MockProductSourceAdapter implements ProductSourceAdapter {
    private final List<Batch> batches;

    public MockProductSourceAdapter(ObjectMapper mapper) throws IOException {
        batches = List.of(read(mapper, "seed-a.json"), read(mapper, "import-b.json"));
    }

    private Batch read(ObjectMapper mapper, String file) throws IOException {
        try (var input = new ClassPathResource("fixtures/" + file).getInputStream()) {
            return mapper.readValue(input, Batch.class);
        }
    }

    public List<Batch> batches() {
        return batches;
    }
}
