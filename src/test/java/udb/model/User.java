package udb.model;

import udb.annotation.*;

@Model
public class User {
    @Id int id;
    String name;
    @Unique String email;
    Integer age;
    @Default("") String bio;
    @Default("USER") String role;
    @Default("false") boolean active;

    public User() {}

    public User(String name, String email, Integer age) {
        this.name = name;
        this.email = email;
        this.age = age;
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public Integer getAge() { return age; }
    public String getBio() { return bio; }
    public String getRole() { return role; }
    public boolean isActive() { return active; }

    public void setId(int id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setEmail(String email) { this.email = email; }
    public void setAge(Integer age) { this.age = age; }
    public void setBio(String bio) { this.bio = bio; }
    public void setRole(String role) { this.role = role; }
    public void setActive(boolean active) { this.active = active; }
}
