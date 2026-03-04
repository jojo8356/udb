package udb.model;

import udb.annotation.*;

@Model
public class Comment {
    @Id int id;
    String text;
    int articleId;
    Article article;

    public Comment() {}

    public int getId() { return id; }
    public String getText() { return text; }
    public int getArticleId() { return articleId; }
    public Article getArticle() { return article; }

    public void setId(int id) { this.id = id; }
    public void setText(String text) { this.text = text; }
    public void setArticleId(int articleId) { this.articleId = articleId; }
    public void setArticle(Article article) { this.article = article; }
}
