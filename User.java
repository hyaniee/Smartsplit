
import java.util.Objects;

public class User {

    private final String userId;
    private final String name;

    public User(String userId, String name) {
        if (userId == null || userId.trim().isEmpty()) {
            throw new IllegalArgumentException("User ID cannot be empty.");
        }

        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name cannot be empty.");
        }

        // FileManager joins user IDs with ";" and "=" inside one CSV column
        // (e.g. "u1;u2" and "u1=60;u2=40"), so IDs may only use safe characters.
        if (!isValidUserId(userId.trim())) {
            throw new IllegalArgumentException(
                    "User ID can only contain letters, numbers, '_' and '-'.");
        }

        this.userId = userId.trim();
        this.name = name.trim();
    }

    /** Letters, numbers, '_' and '-' only. InputValidator can reuse this. */
    public static boolean isValidUserId(String userId) {
        return userId != null && userId.matches("[A-Za-z0-9_-]+");
    }

    public String getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof User)) {
            return false;
        }

        User other = (User) obj;
        return userId.equals(other.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId);
    }

    @Override
    public String toString() {
        return "User{" +
                "userId='" + userId + '\'' +
                ", name='" + name + '\'' +
                '}';
    }
}
