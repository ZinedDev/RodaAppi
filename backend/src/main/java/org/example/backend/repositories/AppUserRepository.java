package org.example.backend.repositories;

import org.example.backend.models.AppUser;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppUserRepository extends MongoRepository<AppUser, String> {

    boolean existsByUsernameKey(String usernameKey);
}
