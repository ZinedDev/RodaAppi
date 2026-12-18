package org.example.backend.config;

import org.example.backend.models.AppUser;
import org.example.backend.models.CapoEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Läuft bei jedem Start des Servers (darf beliebig oft laufen):
 * 1) Eindeutiger Index auf dem Nutzernamen, damit jeder Name nur einmal vergeben werden kann,
 *    auch wenn zwei Personen im selben Moment denselben Namen wählen.
 * 2) Aufräumen alter Daten: Früher wurde der Vorname aus dem Google-/GitHub-Konto beim Nutzer
 *    (username) und beim Event (creatorName) gespeichert. Diese Namen werden gelöscht; jeder wählt
 *    beim nächsten Besuch einen eigenen Nutzernamen.
 */
@Component
public class UserDataSetup implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(UserDataSetup.class);

    private final MongoTemplate mongoTemplate;

    public UserDataSetup(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        mongoTemplate.indexOps(AppUser.class).createIndex(new Index()
                .on("usernameKey", Sort.Direction.ASC)
                .unique()
                .partial(PartialIndexFilter.of(Criteria.where("usernameKey").type(2)))
                .named("unique_username"));

        // alte Namen aus dem Login-Konto: Nutzer ohne selbst gewählten Namen (kein usernameKey)
        long users = mongoTemplate.updateMulti(
                new Query(Criteria.where("usernameKey").exists(false).and("username").exists(true)),
                new Update().unset("username"), AppUser.class).getModifiedCount();
        long events = mongoTemplate.updateMulti(
                new Query(Criteria.where("creatorName").exists(true)),
                new Update().unset("creatorName"), CapoEvent.class).getModifiedCount();
        if (users > 0 || events > 0) {
            LOG.info("removed old login names from {} users and {} events", users, events);
        }
    }
}
