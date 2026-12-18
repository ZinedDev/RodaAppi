package org.example.backend.controllers;

import org.example.backend.models.EventImage;
import org.example.backend.repositories.AppUserRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.example.backend.testsupport.TestUsers;
import org.example.backend.repositories.EventImageRepository;
import org.example.backend.services.EventExpiryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.example.backend.testsupport.TestEvents.json;
import static org.example.backend.testsupport.TestLogin.asUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ImageControllerTest {

    private static final String OWNER = "owner-1";
    private static final String OTHER = "other-2";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EventImageRepository imageRepo;
    @Autowired
    private CapoEventRepository capoEventRepo;
    @Autowired
    private AppUserRepository appUserRepo;
    @Autowired
    private EventExpiryService expiryService;

    @BeforeEach
    void setUp() {
        appUserRepo.deleteAll();
        TestUsers.withUsername(appUserRepo, OWNER, "Owner");
        TestUsers.withUsername(appUserRepo, OTHER, "Other");
        imageRepo.deleteAll();
        capoEventRepo.deleteAll();
    }

    // kleinste Datei, die wie ein JPEG beginnt, mit so vielen Bytes wie gewünscht
    private static byte[] jpeg(int size) {
        byte[] bytes = new byte[size];
        bytes[0] = (byte) 0xFF;
        bytes[1] = (byte) 0xD8;
        bytes[2] = (byte) 0xFF;
        bytes[3] = (byte) 0xE0;
        return bytes;
    }

    private static MockMultipartFile part(String name, byte[] bytes) {
        return new MockMultipartFile(name, name + ".jpg", "image/jpeg", bytes);
    }

    private String upload(String userId) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).file(part("small", jpeg(500))).with(asUser(userId)))
                .andExpect(status().isCreated())
                .andReturn();
        return new ObjectMapper().readTree(result.getResponse().getContentAsString()).get("url").asString();
    }

    @Test
    void upload_needsLoginAndCsrfToken() throws Exception {
        mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).file(part("small", jpeg(500))).with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).file(part("small", jpeg(500))))
                .andExpect(status().isForbidden());
        assertEquals(0, imageRepo.count());
    }

    @Test
    void uploadedPicture_isPublic_inTwoSizes_andAlwaysServedAsJpeg() throws Exception {
        String url = upload(OWNER);
        assertTrue(url.matches("^/api/images/[0-9a-f]{32}$"));

        mockMvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(jpeg(2000)));
        mockMvc.perform(get(url).param("size", "small"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(jpeg(500)));

        mockMvc.perform(get("/api/images/0123456789abcdef0123456789abcdef")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/images/not-an-id")).andExpect(status().isNotFound());
    }

    @Test
    void upload_rejectsOtherFilesAndLargeFiles() throws Exception {
        byte[] html = "<html><script>alert(1)</script></html>".getBytes();
        mockMvc.perform(multipart("/api/images").file(part("image", html)).file(part("small", jpeg(500))).with(asUser(OWNER)))
                .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(multipart("/api/images").file(part("image", jpeg(301 * 1024))).file(part("small", jpeg(500))).with(asUser(OWNER)))
                .andExpect(status().isContentTooLarge());
        mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).with(asUser(OWNER)))
                .andExpect(status().isBadRequest());
        assertEquals(0, imageRepo.count());
    }

    @Test
    void upload_isLimitedPerUser() throws Exception {
        // höchstens 5 Bilder, die noch zu keinem Event gehören
        for (int i = 0; i < 5; i++) {
            upload(OWNER);
        }
        mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).file(part("small", jpeg(500))).with(asUser(OWNER)))
                .andExpect(status().isTooManyRequests());
        // andere Nutzer sind davon nicht betroffen
        upload(OTHER);
    }

    @Test
    void event_acceptsOnlyOwnUploadedPictures_neverForeignLinks() throws Exception {
        String own = upload(OWNER);
        String foreign = upload(OTHER);

        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("RODA", "Roda", foreign, "19:00", null, inDays(3))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("RODA", "Roda", "https://example.com/pic.jpg", "19:00", null, inDays(3))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("RODA", "Roda", own, "19:00", null, inDays(3))))
                .andExpect(status().isCreated());
    }

    @Test
    void cleanUp_deletesOldPicturesWithoutEvent_butKeepsUsedAndFreshOnes() throws Exception {
        String used = upload(OWNER);
        String unused = upload(OWNER);
        String fresh = upload(OWNER);
        mockMvc.perform(post("/api/capoevent").with(asUser(OWNER)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("RODA", "Roda", used, "19:00", null, inDays(3))))
                .andExpect(status().isCreated());

        // "used" und "unused" sind zwei Tage alt, "fresh" wurde gerade erst hochgeladen
        for (String url : new String[]{used, unused}) {
            EventImage image = imageRepo.findById(url.substring("/api/images/".length())).orElseThrow();
            imageRepo.save(new EventImage(image.id(), image.ownerId(), image.data(), image.smallData(), LocalDateTime.now().minusDays(2)));
        }

        expiryService.cleanUp();

        assertTrue(imageRepo.existsById(used.substring("/api/images/".length())));
        assertFalse(imageRepo.existsById(unused.substring("/api/images/".length())));
        assertTrue(imageRepo.existsById(fresh.substring("/api/images/".length())));
    }

    @Test
    void upload_limitHolds_evenWithManyUploadsAtTheSameTime() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(10);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(multipart("/api/images").file(part("image", jpeg(2000))).file(part("small", jpeg(500))).with(asUser(OWNER)))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int created = 0;
        for (java.util.concurrent.Future<Integer> result : results) {
            if (result.get() == 201) {
                created++;
            }
        }
        pool.shutdown();
        org.junit.jupiter.api.Assertions.assertEquals(5, created);
        org.junit.jupiter.api.Assertions.assertEquals(5, imageRepo.count());
    }
}
