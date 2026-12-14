package org.example.backend.services;
import org.example.backend.models.BookmarkContainer;
import org.example.backend.repositories.BookmarkContainerRepository;
import org.example.backend.repositories.CapoEventRepository;
import org.springframework.stereotype.Service;

import java.util.*;


@Service
public class BookmarkService {

    static final int MAX_BOOKMARKS_PER_USER = 500;

    BookmarkContainerRepository bookmarkContainerRepo;
    CapoEventRepository capoEventRepo;
    public BookmarkService(BookmarkContainerRepository bookmarkContainerRepo, CapoEventRepository capoEventRepo) {
        this.bookmarkContainerRepo = bookmarkContainerRepo;
        this.capoEventRepo = capoEventRepo;
    }

    void validateIds(String userId, String eventId){
        if (userId == null || eventId == null){
            throw new IllegalArgumentException("cannot access bookmarks if userId is null or eventId is null");
        }
    }

    private BookmarkContainer createBookmark(String userId){
        return bookmarkContainerRepo.save(new BookmarkContainer(userId, new ArrayList<>()));
    }

    public List<String> getAllBookmarkedEventsFromUser(String userId){

        BookmarkContainer bookMark = bookmarkContainerRepo.findById(userId).orElse(null);
        if(bookMark == null){
            return new ArrayList<>();
        }
        return bookMark.bookmarkedIds();
    }

    public boolean addEventIdToBookmarks(String userId, String eventId){

        validateIds(userId, eventId);

        // nur existierende Events können gemerkt werden
        if (!capoEventRepo.existsById(eventId)) {
            throw new NoSuchElementException("cannot bookmark event " + eventId + ", as it does not exist");
        }

        BookmarkContainer bookmark = bookmarkContainerRepo.findById(userId).orElse(null);
        if (bookmark == null){
            bookmark = createBookmark(userId);
        }

        if (bookmark.bookmarkedIds().contains(eventId)){
            throw new MatchException("event is already bookmarked", new Throwable());
        }

        if (bookmark.bookmarkedIds().size() >= MAX_BOOKMARKS_PER_USER) {
            throw new IllegalArgumentException("cannot bookmark more than " + MAX_BOOKMARKS_PER_USER + " events");
        }

        bookmark.bookmarkedIds().add(eventId);
        bookmarkContainerRepo.save(bookmark);
        return bookmark.bookmarkedIds().contains(eventId);
    }

    public boolean removeEventIdFromBookmark(String userId, String eventId) {

        validateIds(userId, eventId);

        BookmarkContainer bookmark = bookmarkContainerRepo.findById(userId).orElseThrow(() -> new NoSuchElementException("no bookmarks found for user " + userId));

        bookmark.bookmarkedIds().remove(eventId);
        if (bookmark.bookmarkedIds().isEmpty()) {
            bookmarkContainerRepo.deleteById(userId);
        }
        else {
            bookmarkContainerRepo.save(bookmark);
        }

        return !bookmark.bookmarkedIds().contains(eventId);
    }


}
