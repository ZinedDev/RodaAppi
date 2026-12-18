package org.example.backend.config;

import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.DelegatingServletInputStream;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RequestSizeLimitFilterTest {

    private static ServletInputStream stream(int size) {
        return new RequestSizeLimitFilter.LimitedInputStream(new DelegatingServletInputStream(new ByteArrayInputStream(new byte[size])));
    }

    @Test
    void bodyWithoutSizeInfo_isStoppedWhileReading_whenTooLarge() {
        ServletInputStream tooLarge = stream(RequestSizeLimitFilter.MAX_BODY_BYTES + 1);
        assertThrows(IOException.class, tooLarge::readAllBytes);
    }

    @Test
    void bodyUpToTheLimit_isReadNormally() throws IOException {
        assertEquals(RequestSizeLimitFilter.MAX_BODY_BYTES, stream(RequestSizeLimitFilter.MAX_BODY_BYTES).readAllBytes().length);
    }
}
