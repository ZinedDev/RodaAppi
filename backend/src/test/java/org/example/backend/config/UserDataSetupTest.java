package org.example.backend.config;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
class UserDataSetupTest {

    @Autowired
    private MongoTemplate mongoTemplate;
    @Autowired
    private UserDataSetup setup;

    @Test
    void removesOldLoginNames_keepsChosenNames_andNamesAreUnique() {
        mongoTemplate.dropCollection("appUser");
        mongoTemplate.dropCollection("events");
        mongoTemplate.insert(new Document("_id", "old").append("username", "Ana"), "appUser");
        mongoTemplate.insert(new Document("_id", "new").append("username", "Formiga").append("usernameKey", "formiga"), "appUser");
        mongoTemplate.insert(new Document("_id", "ev").append("creatorId", "old").append("creatorName", "Ana"), "events");

        setup.run(null);
        setup.run(null);

        assertFalse(mongoTemplate.findById("old", Document.class, "appUser").containsKey("username"));
        assertEquals("Formiga", mongoTemplate.findById("new", Document.class, "appUser").getString("username"));
        assertFalse(mongoTemplate.findById("ev", Document.class, "events").containsKey("creatorName"));

        Document duplicate = new Document("_id", "other").append("username", "FORMIGA").append("usernameKey", "formiga");
        assertThrows(DuplicateKeyException.class, () -> mongoTemplate.insert(duplicate, "appUser"));
    }
}
