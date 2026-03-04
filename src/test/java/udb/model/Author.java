package udb.model;

import udb.annotation.*;

import java.util.List;

@Model
public class Author {
    @Id int id;
    String name;
    List<Article> articles;

    public Author() {}

    public int getId() { return id; }
    public String getName() { return name; }
    public List<Article> getArticles() { return articles; }

    public void setId(int id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setArticles(List<Article> articles) { this.articles = articles; }
}
