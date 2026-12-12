package cn.interview.coach;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/account")
class Accounts {
    private final JdbcTemplate db;
    private final SecureRandom random = new SecureRandom();

    Accounts(JdbcTemplate db) {
        this.db = db;
    }

    record Credentials(String name, String password) {}
    record User(UUID id, String name) {}
    record Identity(String name) {}

    static User current(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        return session == null ? null : (User) session.getAttribute("student");
    }

    @GetMapping
    Identity identity(HttpServletRequest request) {
        User user = current(request);
        return new Identity(user == null ? "" : user.name());
    }

    private String validate(Credentials input) {
        String name = input.name() == null ? "" : input.name().strip().toLowerCase(Locale.ROOT);
        if (!name.matches("[a-z0-9_\\p{IsHan}]{2,24}") || input.password() == null
                || input.password().length() < 8 || input.password().length() > 128) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "用户名为 2 到 24 个汉字、字母、数字或下划线，密码为 8 到 128 位");
        }
        return name;
    }

    private byte[] hash(String password, byte[] salt) {
        var spec = new PBEKeySpec(password.toCharArray(), salt, 600000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        } finally {
            spec.clearPassword();
        }
    }

    @PostMapping("/register")
    Identity register(@RequestBody Credentials input, HttpServletRequest request) {
        String name = validate(input);
        byte[] salt = new byte[16];
        random.nextBytes(salt);
        User user = new User(UUID.randomUUID(), name);
        try {
            db.update("INSERT INTO local_account(id,username,salt,password_hash) VALUES (?,?,?,?)",
                    user.id(), name, salt, hash(input.password(), salt));
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "这个用户名已经注册");
        }
        return signIn(request, user);
    }

    @PostMapping("/login")
    Identity login(@RequestBody Credentials input, HttpServletRequest request) {
        String name = validate(input);
        var users = db.query("SELECT * FROM local_account WHERE username=?", (rs, i) -> {
            if (!MessageDigest.isEqual(hash(input.password(), rs.getBytes("salt")), rs.getBytes("password_hash"))) {
                return null;
            }
            return new User(rs.getObject("id", UUID.class), name);
        }, name);
        if (users.isEmpty() || users.getFirst() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户名或密码错误");
        }
        return signIn(request, users.getFirst());
    }

    private Identity signIn(HttpServletRequest request, User user) {
        logout(request);
        request.getSession().setAttribute("student", user);
        return new Identity(user.name());
    }

    @PostMapping("/logout")
    Identity logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        return new Identity("");
    }
}
