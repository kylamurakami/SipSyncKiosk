
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class DatabaseConnection {

    private static final String URL =
            "jdbc:mysql://localhost:3306/sipsync_db";

    private static final String USER = "root";
    private static final String PASSWORD = "";

    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    public static void main(String[] args) {
        try (Connection conn = getConnection()) {

            System.out.println("MySQL connected successfully!");
            System.out.println("Database engine: " +
                    conn.getMetaData().getDatabaseProductName());
            System.out.println("Database URL: " +
                    conn.getMetaData().getURL());
            System.out.println("Database name: " +
                    conn.getCatalog());

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}
