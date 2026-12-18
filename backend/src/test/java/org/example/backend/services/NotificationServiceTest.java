package org.example.backend.services;

import org.example.backend.enums.NotificationType;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.NotificationRepository;
import org.example.backend.testsupport.TestEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.example.backend.testsupport.TestEvents.inDays;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class NotificationServiceTest {

    @Autowired
    private NotificationService notificationService;
    @Autowired
    private NotificationRepository notificationRepo;
    @Autowired
    private BookmarkContainerRepository bookmarkRepo;

    @BeforeEach
    void setUp() {
        notificationRepo.deleteAll();
        bookmarkRepo.deleteAll();
    }

    @Test
    void eachPersonKeepsAtMost50Notifications_andMarkAllReadWorksInOneGo() {
        List<String> ids = IntStream.range(0, 60).mapToObj(i -> "ev" + i).toList();
        bookmarkRepo.save(new BookmarkContainer("fan", new ArrayList<>(ids)));

        for (String id : ids) {
            notificationService.notifyBookmarkers(TestEvents.roda(id, "owner", "Roda " + id, inDays(3)), NotificationType.EVENT_CHANGED);
        }

        assertEquals(NotificationService.MAX_PER_USER, notificationRepo.countByUserId("fan"));

        notificationService.markAllRead("fan");
        assertTrue(notificationRepo.findAll().stream().allMatch(n -> n.read()));
    }
}
