package com.library.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Domain model representing a book record in the catalog.
 */
public class Book {

    private int bookId;
    private String isbn;
    private String title;
    private String author;
    private String category;
    private String publisher;
    private Integer publishYear;
    private String shelfLocation;
    private int totalCopies;
    private int availableCopies;
    private String createdAt;
    private String updatedAt;

    public int getBookId() { return bookId; }
    public void setBookId(int bookId) { this.bookId = bookId; }

    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }

    public Integer getPublishYear() { return publishYear; }
    public void setPublishYear(Integer publishYear) { this.publishYear = publishYear; }

    public String getShelfLocation() { return shelfLocation; }
    public void setShelfLocation(String shelfLocation) { this.shelfLocation = shelfLocation; }

    public int getTotalCopies() { return totalCopies; }
    public void setTotalCopies(int totalCopies) { this.totalCopies = totalCopies; }

    public int getAvailableCopies() { return availableCopies; }
    public void setAvailableCopies(int availableCopies) { this.availableCopies = availableCopies; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("bookId", bookId);
        map.put("isbn", isbn);
        map.put("title", title);
        map.put("author", author);
        map.put("category", category);
        map.put("publisher", publisher != null ? publisher : "");
        map.put("publishYear", publishYear);
        map.put("shelfLocation", shelfLocation != null ? shelfLocation : "");
        map.put("totalCopies", totalCopies);
        map.put("availableCopies", availableCopies);
        map.put("issuedCopies", Math.max(0, totalCopies - availableCopies));
        map.put("createdAt", createdAt);
        map.put("updatedAt", updatedAt);
        return map;
    }
}
