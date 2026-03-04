package udb.model;

import udb.annotation.*;

import java.util.List;

@Model
public class Article {
    @Id int id;
    String title;
    int authorId;
    Author author;
    List<Comment> comments;

    public Article() {}

    public int getId() { return id; }
    public String getTitle() { return title; }
    public int getAuthorId() { return authorId; }
    public Author getAuthor() { return author; }
    public List<Comment> getComments() { return comments; }

    public void setId(int id) { this.id = id; }
    public void setTitle(String title) { this.title = title; }
    public void setAuthorId(int authorId) { this.authorId = authorId; }
    public void setAuthor(Author author) { this.author = author; }
    public void setComments(List<Comment> comments) { this.comments = comments; }
}
