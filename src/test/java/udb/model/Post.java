package udb.model;

import udb.annotation.*;

@Model
public class Post {
    @Id int id;
    @Length(max = 200) String title;
    @Text String content;
    @Default("false") boolean published;
    int authorId;

    public Post() {}

    public Post(String title, String content, int authorId) {
        this.title = title;
        this.content = content;
        this.authorId = authorId;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public boolean isPublished() { return published; }
    public int getAuthorId() { return authorId; }

    public void setId(int id) { this.id = id; }
    public void setTitle(String title) { this.title = title; }
    public void setContent(String content) { this.content = content; }
    public void setPublished(boolean published) { this.published = published; }
    public void setAuthorId(int authorId) { this.authorId = authorId; }
}
