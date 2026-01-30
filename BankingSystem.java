import java.sql.*;
import java.util.Scanner;

public class BankingSystem {
    static Scanner sc = new Scanner(System.in);
    static Connection conn;

    // ------------------ DATABASE CONNECTION ------------------
    public static Connection getConnection() {
        String url = "jdbc:mysql://localhost:3306/banksystem";
        String user = "root"; // change if needed
        String pass = "root"; // change if needed

        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
            Connection conn = DriverManager.getConnection(url, user, pass);
            System.out.println(" Connected to database.");
            return conn;
        } catch (Exception e) {
            System.out.println(" Database connection error: " + e.getMessage());
            return null;
        }
    }

    // ------------------ MAIN MENU ------------------
    public static void main(String[] args) {
        conn = getConnection();

        if (conn == null) {
            System.out.println(" Cannot continue without DB connection.");
            return;
        }

        while (true) {
            try {
                System.out.println("\n===== BANK SYSTEM MENU =====");
                System.out.println("1. Create Account");
                System.out.println("2. View Accounts");
                System.out.println("3. Deposit Money");
                System.out.println("4. Withdraw Money");
                System.out.println("5. Transfer Funds");
                System.out.println("6. Check Balance");
                System.out.println("7. View Transaction History");
                System.out.println("8. Update Account Details");
                System.out.println("9. Delete Account");
                System.out.println("10. Exit");
                System.out.print("Choose: ");

                int choice = Integer.parseInt(sc.nextLine().trim());

                switch (choice) {
                    case 1 -> createAccount();
                    case 2 -> viewAccounts();
                    case 3 -> depositMoney();
                    case 4 -> withdrawMoney();
                    case 5 -> transferFunds();
                    case 6 -> checkBalance();
                    case 7 -> viewTransactions();
                    case 8 -> updateAccountDetails();
                    case 9 -> deleteAccount();
                    case 10 -> {
                        System.out.println(" Exiting...");
                        conn.close();
                        sc.close();
                        System.exit(0);
                    }
                    default -> System.out.println(" Invalid choice.");
                }
            } catch (NumberFormatException e) {
                System.out.println(" Invalid input. Please enter a number.");
            } catch (SQLException e) {
                System.out.println(" SQL Error: " + e.getMessage());
            }
        }
    }

    // ------------------ CREATE ACCOUNT ------------------
    static void createAccount() {
        try {
            System.out.print("Enter name: ");
            String name = sc.nextLine().trim();
            if (name.isEmpty()) {
                System.out.println(" Name cannot be empty.");
                return;
            }

            System.out.print("Enter initial balance: ");
            double balance = Double.parseDouble(sc.nextLine().trim());
            if (balance < 0) {
                System.out.println(" Balance cannot be negative.");
                return;
            }

            String sql = "INSERT INTO accounts(name, balance) VALUES (?, ?)";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, name);
                ps.setDouble(2, balance);
                ps.executeUpdate();
                System.out.printf(" Account created successfully with balance: ₹%,.0f%n", balance);
            }
        } catch (SQLException e) {
            System.out.println(" SQL Error: " + e.getMessage());
        } catch (NumberFormatException e) {
            System.out.println(" Invalid balance format.");
        }
    }

    // ------------------ VIEW ACCOUNTS ------------------
    static void viewAccounts() {
        String sql = "SELECT * FROM accounts";
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            System.out.println("\n--- Accounts ---");
            boolean hasResults = false;
            while (rs.next()) {
                hasResults = true;
                int id = rs.getInt("id");
                String name = rs.getString("name");
                double balance = rs.getDouble("balance");
                System.out.printf("ID: %d | Name: %s | Balance: ₹%,.0f%n", id, name, balance);
            }
            if (!hasResults)
                System.out.println("No accounts found.");
        } catch (SQLException e) {
            System.out.println(" SQL Error: " + e.getMessage());
        }
    }

    // ------------------ DEPOSIT MONEY ------------------
    static void depositMoney() {
        try {
            System.out.print("Enter account ID: ");
            int id = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Enter amount to deposit: ");
            double amount = Double.parseDouble(sc.nextLine().trim());

            if (amount <= 0) {
                System.out.println(" Amount must be positive.");
                return;
            }

            if (updateAccountBalance(id, amount)) {
                logTransaction(id, "DEPOSIT", amount, null);
                System.out.printf("₹%,.0f deposited successfully.%n", amount);
            } else {
                System.out.println(" Account not found.");
            }
        } catch (Exception e) {
            System.out.println(" Error: " + e.getMessage());
        }
    }

    // ------------------ WITHDRAW MONEY ------------------
    static void withdrawMoney() {
        try {
            System.out.print("Enter account ID: ");
            int id = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Enter amount to withdraw: ");
            double amount = Double.parseDouble(sc.nextLine().trim());

            double currentBalance = getAccountBalance(id);
            if (currentBalance < amount || currentBalance < 0) {
                System.out.println(" Insufficient balance or invalid account.");
                return;
            }

            if (updateAccountBalance(id, -amount)) {
                logTransaction(id, "WITHDRAW", amount, null);
                System.out.printf(" ₹%,.0f withdrawn successfully.%n", amount);
            }
        } catch (Exception e) {
            System.out.println(" Error: " + e.getMessage());
        }
    }

    // ------------------ TRANSFER FUNDS ------------------
    static void transferFunds() {
        try {
            conn.setAutoCommit(false);
            System.out.print("Sender ID: ");
            int sender = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Receiver ID: ");
            int receiver = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Amount: ");
            double amount = Double.parseDouble(sc.nextLine().trim());

            double senderBal = getAccountBalance(sender);
            if (senderBal < amount || senderBal < 0) {
                System.out.println(" Insufficient balance or invalid sender.");
                conn.rollback();
                return;
            }

            if (!accountExists(receiver)) {
                System.out.println(" Receiver not found.");
                conn.rollback();
                return;
            }

            updateAccountBalance(sender, -amount);
            updateAccountBalance(receiver, amount);

            logTransaction(sender, "TRANSFER-OUT", amount, receiver);
            logTransaction(receiver, "TRANSFER-IN", amount, sender);

            conn.commit();
            System.out.printf(" ₹%,.0f transferred successfully from ID %d to ID %d.%n", amount, sender, receiver);
        } catch (Exception e) {
            try {
                conn.rollback();
            } catch (SQLException ex) {
                System.out.println(" Rollback failed: " + ex.getMessage());
            }
            System.out.println(" Transfer failed: " + e.getMessage());
        } finally {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException e) {
                System.out.println(" Auto-commit reset error: " + e.getMessage());
            }
        }
    }

    // ------------------ CHECK BALANCE ------------------
    static void checkBalance() {
        try {
            System.out.print("Enter account ID: ");
            int id = Integer.parseInt(sc.nextLine().trim());
            double balance = getAccountBalance(id);
            if (balance >= 0)
                System.out.printf(" Current Balance: ₹%,.0f%n", balance);
            else
                System.out.println(" Account not found.");
        } catch (Exception e) {
            System.out.println(" Error: " + e.getMessage());
        }
    }

    // ------------------ VIEW TRANSACTIONS ------------------
    static void viewTransactions() {
        try {
            System.out.print("Enter account ID: ");
            int id = Integer.parseInt(sc.nextLine().trim());

            String sql = "SELECT * FROM transactions WHERE account_id = ? ORDER BY transaction_time DESC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    System.out.println("\n--- Transaction History ---");
                    boolean hasResults = false;
                    while (rs.next()) {
                        hasResults = true;
                        double amount = rs.getDouble("amount");
                        String type = rs.getString("type");
                        Integer related = rs.getObject("related_account") != null ? rs.getInt("related_account") : null;
                        Timestamp time = rs.getTimestamp("transaction_time");

                        System.out.printf("%s | ₹%,.0f", type, amount);
                        if (related != null)
                            System.out.printf(" | Related Acc: %d", related);
                        System.out.printf(" | %s%n", time);
                    }
                    if (!hasResults)
                        System.out.println("No transactions found.");
                }
            }
        } catch (Exception e) {
            System.out.println(" Error: " + e.getMessage());
        }
    }

    // ------------------ UPDATE ACCOUNT DETAILS ------------------
    static void updateAccountDetails() {
        try {
            System.out.print("Enter account ID to update: ");
            int id = Integer.parseInt(sc.nextLine().trim());

            if (!accountExists(id)) {
                System.out.println(" Account not found.");
                return;
            }

            System.out.println("\n--- What do you want to update? ---");
            System.out.println("1. Name");
            System.out.println("2. Balance (Admin access)");
            System.out.print("Choose: ");
            int choice = Integer.parseInt(sc.nextLine().trim());

            switch (choice) {
                case 1 -> {
                    System.out.print("Enter new name: ");
                    String newName = sc.nextLine().trim();
                    if (newName.isEmpty()) {
                        System.out.println(" Name cannot be empty.");
                        return;
                    }
                    String sql = "UPDATE accounts SET name = ? WHERE id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setString(1, newName);
                        ps.setInt(2, id);
                        if (ps.executeUpdate() > 0)
                            System.out.println(" Name updated successfully.");
                    }
                }

                case 2 -> {
                    System.out.print("Enter new balance: ");
                    double newBalance = Double.parseDouble(sc.nextLine().trim());
                    if (newBalance < 0) {
                        System.out.println(" Balance cannot be negative.");
                        return;
                    }
                    String sql = "UPDATE accounts SET balance = ? WHERE id = ?";
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.setDouble(1, newBalance);
                        ps.setInt(2, id);
                        if (ps.executeUpdate() > 0)
                            System.out.printf(" Balance updated to ₹%,.0f successfully.%n", newBalance);
                    }
                }

                default -> System.out.println(" Invalid choice.");
            }
        } catch (NumberFormatException e) {
            System.out.println(" Invalid input format.");
        } catch (SQLException e) {
            System.out.println(" SQL Error: " + e.getMessage());
        }
    }

    // ------------------ DELETE ACCOUNT ------------------
    static void deleteAccount() {
        try {
            System.out.print("Enter account ID to delete: ");
            int id = Integer.parseInt(sc.nextLine().trim());

            String sql = "DELETE FROM accounts WHERE id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, id);
                int rows = ps.executeUpdate();
                if (rows > 0)
                    System.out.println(" Account deleted successfully.");
                else
                    System.out.println(" Account not found.");
            }
        } catch (Exception e) {
            System.out.println(" Error: " + e.getMessage());
        }
    }

    // ------------------ HELPER METHODS ------------------
    static double getAccountBalance(int id) throws SQLException {
        String sql = "SELECT balance FROM accounts WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getDouble("balance");
            }
        }
        return -1;
    }

    static boolean updateAccountBalance(int id, double delta) throws SQLException {
        String sql = "UPDATE accounts SET balance = balance + ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDouble(1, delta);
            ps.setInt(2, id);
            return ps.executeUpdate() > 0;
        }
    }

    static boolean accountExists(int id) throws SQLException {
        String sql = "SELECT id FROM accounts WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    static void logTransaction(int accId, String type, double amount, Integer relatedAcc) throws SQLException {
        String sql = "INSERT INTO transactions(account_id, type, amount, related_account) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, accId);
            ps.setString(2, type);
            ps.setDouble(3, amount);
            if (relatedAcc != null)
                ps.setInt(4, relatedAcc);
            else
                ps.setNull(4, Types.INTEGER);
            ps.executeUpdate();
        }
    }
}
