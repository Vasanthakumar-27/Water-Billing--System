import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.border.*;
import java.awt.*;
import java.awt.event.*;
import java.sql.*;
import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
// Remove these imports if you do NOT have JFreeChart in your classpath:
// import org.jfree.chart.ChartFactory;
// import org.jfree.chart.ChartPanel;
// import org.jfree.chart.JFreeChart;
// import org.jfree.data.category.DefaultCategoryDataset;


public class WaterBillingSystem {
    private static Connection conn;
    private static final String DB_URL = "jdbc:sqlite:water_billing.db";
    private static String currentUser;
    private static String currentRole;
    private static int currentUserId;
    private static double currentRate = 5.0;
    
    // Selection tracking
    private static int selectedBillId = -1;
    private static int selectedNotificationId = -1;
    private static int selectedUserIdInAdmin = -1;

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel("javax.swing.plaf.nimbus.NimbusLookAndFeel");
        } catch (Exception e) {
            // Fallback to default look-and-feel
        }
        SwingUtilities.invokeLater(() -> {
            initializeDatabase();
            showLoginWindow();
        });
    }

    private static void initializeDatabase() {
        try {
            // Ensure the SQLite JDBC driver is loaded
            Class.forName("org.sqlite.JDBC");
            conn = DriverManager.getConnection(DB_URL);
            Statement stmt = conn.createStatement();
            
            stmt.execute("CREATE TABLE IF NOT EXISTS users (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "username TEXT UNIQUE NOT NULL, " +
                    "password TEXT NOT NULL, " +
                    "role TEXT NOT NULL)");
            
            stmt.execute("CREATE TABLE IF NOT EXISTS bills (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "user_id INTEGER NOT NULL, " +
                    "username TEXT NOT NULL, " +
                    "previous_reading REAL NOT NULL, " +
                    "current_reading REAL NOT NULL, " +
                    "consumption REAL NOT NULL, " +
                    "amount REAL NOT NULL, " +
                    "month TEXT NOT NULL, " +
                    "status TEXT DEFAULT 'PENDING', " +
                    "photo_path TEXT, " +
                    "submission_date TEXT, " +
                    "FOREIGN KEY(user_id) REFERENCES users(id))");
            
            stmt.execute("CREATE TABLE IF NOT EXISTS notifications (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "user_id INTEGER NOT NULL, " +
                    "message TEXT NOT NULL, " +
                    "timestamp TEXT NOT NULL, " +
                    "seen INTEGER DEFAULT 0, " +
                    "FOREIGN KEY(user_id) REFERENCES users(id))");

            stmt.execute("CREATE TABLE IF NOT EXISTS rates (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "rate REAL NOT NULL, " +
                "date TEXT NOT NULL, " +
                "admin_id INTEGER NOT NULL, " +
                "FOREIGN KEY(admin_id) REFERENCES users(id))");

            ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM users WHERE role='ADMIN'");
            if (rs.next() && rs.getInt(1) == 0) {
                PreparedStatement pstmt = conn.prepareStatement(
                        "INSERT INTO users (username, password, role) VALUES (?, ?, ?)");
                pstmt.setString(1, "admin");
                pstmt.setString(2, "admin123");
                pstmt.setString(3, "ADMIN");
                pstmt.executeUpdate();
                 try {
             stmt.execute("ALTER TABLE notifications ADD COLUMN seen INTEGER DEFAULT 0");
            } catch (SQLException e) {
                // Column might already exist, ignore the error
                }
            }
        } catch (ClassNotFoundException e) {
            JOptionPane.showMessageDialog(null, "SQLite JDBC driver not found. Please ensure sqlite-jdbc-<version>.jar is in your classpath.");
            System.exit(1);
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Database initialization failed: " + e.getMessage());
        }
        // Ensure 'seen' column exists in notifications table
       
            }

    private static void showLoginWindow() {
        JFrame frame = new JFrame("Water Billing System - Login");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(450, 280);
        frame.getContentPane().setBackground(new Color(248, 248, 248));  // Light grey background

        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 8, 8, 8);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.setBackground(Color.WHITE);
        panel.setOpaque(true);

        JTextField userField = new JTextField(20);
        JPasswordField passField = new JPasswordField(20);
        JButton loginBtn = new JButton("Login");
        JButton registerBtn = new JButton("Register");
        
        loginBtn.setBackground(new Color(210, 180, 140));  // Sand (primary)
        loginBtn.setForeground(Color.BLACK); // for light backgrounds
        loginBtn.setFocusPainted(false);
        
        registerBtn.setBackground(new Color(128, 128, 128));  // Grey (neutral)
        registerBtn.setForeground(Color.WHITE);
        registerBtn.setFocusPainted(false);

        gbc.gridx = 0; gbc.gridy = 0;
        panel.add(new JLabel("Username:"), gbc);
        gbc.gridx = 1;
        panel.add(userField, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(new JLabel("Password:"), gbc);
        gbc.gridx = 1;
        panel.add(passField, gbc);

        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 2;
        // Remove background color from btnPanel to avoid grey area
        JPanel btnPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnPanel.setOpaque(false); // Make the button panel transparent
        btnPanel.add(loginBtn);
        btnPanel.add(registerBtn);
        panel.add(btnPanel, gbc);

        loginBtn.addActionListener(e -> {
            String username = userField.getText().trim();
            String password = new String(passField.getPassword());
            
            if (username.isEmpty() || password.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Please enter both username and password");
                return;
            }

            try {
                PreparedStatement pstmt = conn.prepareStatement(
                        "SELECT id, role FROM users WHERE username=? AND password=?");
                pstmt.setString(1, username);
                pstmt.setString(2, password);
                ResultSet rs = pstmt.executeQuery();

                if (rs.next()) {
                    currentUser = username;
                    currentUserId = rs.getInt("id");
                    currentRole = rs.getString("role");
                    frame.dispose();
                    if (currentRole.equals("ADMIN")) {
                        showAdminDashboard();
                    } else {
                        showUserDashboard();
                    }
                } else {
                    JOptionPane.showMessageDialog(frame, "Invalid credentials");
                }
            } catch (SQLException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(frame, "Login failed: " + ex.getMessage());
            }
        });

        registerBtn.addActionListener(e -> {
            String username = userField.getText().trim();
            String password = new String(passField.getPassword());
            
            if (username.isEmpty() || password.isEmpty()) {
                JOptionPane.showMessageDialog(frame, "Please enter both username and password");
                return;
            }

            try {
                PreparedStatement pstmt = conn.prepareStatement(
                        "INSERT INTO users (username, password, role) VALUES (?, ?, 'USER')");
                pstmt.setString(1, username);
                pstmt.setString(2, password);
                pstmt.executeUpdate();
                JOptionPane.showMessageDialog(frame, "Registration successful! Please login.");
                userField.setText("");
                passField.setText("");
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(frame, "Registration failed: Username already exists");
            }
        });

        frame.add(panel);
        frame.getContentPane().setBackground(new Color(248, 248, 248));  // Light grey background
        panel.setBackground(new Color(248, 248, 248));
        frame.setVisible(true);
    }

    private static void showUserDashboard() {
        selectedBillId = -1;
        selectedNotificationId = -1;
        
        JFrame frame = new JFrame("User Dashboard - " + currentUser);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1000, 650);
        frame.setLocationRelativeTo(null);

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Top panel
        JPanel topPanel = new JPanel(new GridBagLayout());
        topPanel.setBorder(BorderFactory.createTitledBorder("Submit New Bill Request"));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        
        JTextField prevReadingField = new JTextField(15);
        prevReadingField.setEditable(false);
        prevReadingField.setBackground(new Color(240, 240, 240));
        
        JTextField currReadingField = new JTextField(15);
        JTextField monthField = new JTextField(15);
        JLabel photoLabel = new JLabel("No photo uploaded");
        
        // Auto-load previous reading
        loadPreviousReading(prevReadingField);
        
        gbc.gridx = 0; gbc.gridy = 0;
        topPanel.add(new JLabel("Previous Reading:"), gbc);
        gbc.gridx = 1;
        topPanel.add(prevReadingField, gbc);
        gbc.gridx = 2;
        JButton uploadBtn = new JButton("Upload Meter Photo");
        uploadBtn.setBackground(new Color(210, 180, 140));
        uploadBtn.setForeground(Color.BLACK); // for light backgrounds
        uploadBtn.addActionListener(e -> {
            String photoPath = uploadMeterPhoto();
            if (photoPath != null) {
                photoLabel.setText("Photo uploaded ✓");
                photoLabel.putClientProperty("photoPath", photoPath);
            }
        });
        topPanel.add(uploadBtn, gbc);
        
        gbc.gridx = 0; gbc.gridy = 1;
        topPanel.add(new JLabel("Current Reading:"), gbc);
        gbc.gridx = 1;
        topPanel.add(currReadingField, gbc);
        gbc.gridx = 2;
        topPanel.add(photoLabel, gbc);
        
        gbc.gridx = 0; gbc.gridy = 2;
        topPanel.add(new JLabel("Month:"), gbc);
        gbc.gridx = 1;
        topPanel.add(monthField, gbc);
        gbc.gridx = 2;
        JButton submitBtn = new JButton("Submit Bill Request");
        submitBtn.setBackground(new Color(210, 180, 140));
        submitBtn.setForeground(Color.BLACK); // for light backgrounds
        submitBtn.addActionListener(e -> {
            try {
                double prevReading = Double.parseDouble(prevReadingField.getText().trim());
                String currText = currReadingField.getText().trim();
                String month = monthField.getText().trim();
                
                if (currText.isEmpty() || month.isEmpty()) {
                    JOptionPane.showMessageDialog(frame, "Please fill all fields");
                    return;
                }
                
                double currReading = Double.parseDouble(currText);
                
                if (currReading <= prevReading) {
                    JOptionPane.showMessageDialog(frame, "Current reading must be greater than previous reading");
                    return;
                }
                
                String photoPath = (String) photoLabel.getClientProperty("photoPath");
                if (photoPath == null) {
                    JOptionPane.showMessageDialog(frame, "Please upload meter photo before submitting");
                    return;
                }
                
                submitBillRequest(prevReading, currReading, month, photoPath, frame);
                currReadingField.setText("");
                monthField.setText("");
                photoLabel.setText("No photo uploaded");
                photoLabel.putClientProperty("photoPath", null);
                loadPreviousReading(prevReadingField);
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(frame, "Please enter valid numbers for readings");
            }
        });
        topPanel.add(submitBtn, gbc);

        mainPanel.add(topPanel, BorderLayout.NORTH);

        // Center panel with split pane
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setResizeWeight(0.6);

        // Bills panel with list
        JPanel billsPanel = new JPanel(new BorderLayout(5, 5));
        billsPanel.setBorder(BorderFactory.createTitledBorder("Bills (Click to Select)"));
        billsPanel.setBackground(Color.WHITE);
        billsPanel.setOpaque(true);
        
        DefaultListModel<String> billListModel = new DefaultListModel<>();
        JList<String> billList = new JList<>(billListModel);
        billList.setFont(new Font("Monospaced", Font.PLAIN, 12));
        billList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        billList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && billList.getSelectedValue() != null) {
                String selected = billList.getSelectedValue();
                selectedBillId = extractIdFromLine(selected, "ID:");
                selectedNotificationId = -1;
                loadBillDetailsForUser(selectedBillId, frame);
            }
        });
        
        JScrollPane billsScroll = new JScrollPane(billList);
        billsPanel.add(billsScroll, BorderLayout.CENTER);

        // Notifications panel with list
        JPanel notifPanel = new JPanel(new BorderLayout(5, 5));
        notifPanel.setBorder(BorderFactory.createTitledBorder("Notifications (Click to Select)"));
        
        DefaultListModel<String> notifListModel = new DefaultListModel<>();
        JList<String> notifList = new JList<>(notifListModel);
        notifList.setFont(new Font("Monospaced", Font.PLAIN, 11));
        notifList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        notifList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && notifList.getSelectedValue() != null) {
                String selected = notifList.getSelectedValue();
                selectedNotificationId = extractIdFromLine(selected, "ID:");
                selectedBillId = -1;
            }
        });
        
        JScrollPane notifScroll = new JScrollPane(notifList);
        notifPanel.add(notifScroll, BorderLayout.CENTER);

        splitPane.setLeftComponent(billsPanel);
        splitPane.setRightComponent(notifPanel);
        mainPanel.add(splitPane, BorderLayout.CENTER);

        // Bottom panel
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.setBackground(new Color(128, 128, 128));
        refreshBtn.setForeground(Color.WHITE);
        refreshBtn.addActionListener(e -> {
            loadUserBills(billListModel);
            loadNotifications(notifListModel);
            selectedBillId = -1;
            selectedNotificationId = -1;
        });
        
        JButton viewBillBtn = new JButton("View Selected Bill");
        viewBillBtn.setBackground(new Color(210, 180, 140));
        viewBillBtn.setForeground(Color.BLACK); // for light backgrounds
        viewBillBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                viewBillDetails(selectedBillId);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        JButton viewPhotoBtn = new JButton("View Photo");
        viewPhotoBtn.setBackground(new Color(210, 180, 140));
        viewPhotoBtn.setForeground(Color.BLACK); // for light backgrounds
        viewPhotoBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                viewPhoto(selectedBillId);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        JButton printBtn = new JButton("Print Last Approved");
        printBtn.setBackground(new Color(128, 128, 128));
        printBtn.setForeground(Color.WHITE);
        printBtn.addActionListener(e -> printLastApprovedBill());
        
        JButton deleteBtn = new JButton("Delete Selected");
        deleteBtn.setBackground(new Color(64, 64, 64));
        deleteBtn.setForeground(Color.WHITE);
        deleteBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                deleteUserBill(selectedBillId, frame);
                loadUserBills(billListModel);
                selectedBillId = -1;
            } else if (selectedNotificationId > 0) {
                deleteNotification(selectedNotificationId, frame);
                loadNotifications(notifListModel);
                selectedNotificationId = -1;
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill or notification to delete");
            }
        });
        
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.setBackground(new Color(128, 128, 128));
        logoutBtn.setForeground(Color.WHITE);
        logoutBtn.addActionListener(e -> {
            frame.dispose();
            showLoginWindow();
        });

        bottomPanel.add(refreshBtn);
        bottomPanel.add(viewBillBtn);
        bottomPanel.add(viewPhotoBtn);
        bottomPanel.add(printBtn);
        bottomPanel.add(deleteBtn);
        bottomPanel.add(logoutBtn);

        mainPanel.add(bottomPanel, BorderLayout.SOUTH);

        frame.add(mainPanel);
        frame.getContentPane().setBackground(new Color(248, 248, 248));  // Light grey background
        mainPanel.setBackground(new Color(248, 248, 248));
        frame.setVisible(true);

        // Load initial data
        loadUserBills(billListModel);
        loadNotifications(notifListModel);
    }

    private static void showAdminDashboard() {
        selectedBillId = -1;
        selectedUserIdInAdmin = -1;

        JFrame frame = new JFrame("Admin Dashboard");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(1300, 750);
        frame.setLocationRelativeTo(null);

        // Remove Monthly Chart button (bar chart visualization)
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));

        JPanel mainPanel = new JPanel(new BorderLayout(10, 10));
        mainPanel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Top panel
        topPanel.setBorder(BorderFactory.createEtchedBorder());
        JTextField searchField = new JTextField(20);
        JButton searchBtn = new JButton("Search");
        searchBtn.setBackground(new Color(210, 180, 140));
        searchBtn.setForeground(Color.BLACK);
        searchBtn.addActionListener(e -> searchBillsUnified(searchField.getText(), frame));
        topPanel.add(new JLabel("Search:"));
        topPanel.add(searchField);
        topPanel.add(searchBtn);

        // Declare missing fields
        JTextField billIdField = new JTextField(6);
        JTextField userIdField = new JTextField(6);
        JTextField monthField = new JTextField(8);
        JButton refreshBtn = new JButton("Refresh");
        refreshBtn.setBackground(new Color(128, 128, 128));
        refreshBtn.setForeground(Color.WHITE);
        JLabel rateLabel = new JLabel("Rate: ₹" + String.format("%.2f", currentRate));

        try {
            PreparedStatement insertRate = conn.prepareStatement("INSERT INTO rates (rate, date, admin_id) VALUES (?, ?, ?)");
            insertRate.setDouble(1, currentRate);
            insertRate.setString(2, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            insertRate.setInt(3, currentUserId);
            insertRate.executeUpdate();
        } catch (SQLException ex) {
            ex.printStackTrace();
        }

        JButton rateHistoryBtn = new JButton("Rate History");
        rateHistoryBtn.setBackground(new Color(210, 180, 140));
        rateHistoryBtn.setForeground(Color.BLACK); // for light backgrounds
        rateHistoryBtn.addActionListener(e -> showRateHistory(frame));
        topPanel.add(rateHistoryBtn);
        topPanel.add(new JLabel("Bill ID:"));
        topPanel.add(billIdField);
        topPanel.add(new JLabel("User ID:"));
        topPanel.add(userIdField);
        topPanel.add(new JLabel("Month:"));
        topPanel.add(monthField);

        refreshBtn.addActionListener(e -> {
            loadAdminBills(frame);
            loadUserManagement(frame);
            billIdField.setText("");
            userIdField.setText("");
            monthField.setText("");
        });

        topPanel.add(refreshBtn);
        JButton changeRateBtn = new JButton("Change Rate");
        changeRateBtn.setBackground(new Color(210, 180, 140));
        changeRateBtn.setForeground(Color.BLACK); // for light backgrounds
        changeRateBtn.addActionListener(e -> {
            String input = JOptionPane.showInputDialog(frame, "Enter new rate per unit:", currentRate);
            if (input != null) {
                try {
                    currentRate = Double.parseDouble(input);
                    rateLabel.setText("Rate: ₹" + String.format("%.2f", currentRate));

                    // Insert into rates table
                    PreparedStatement insertRate = conn.prepareStatement("INSERT INTO rates (rate, date, admin_id) VALUES (?, ?, ?)");
                    insertRate.setDouble(1, currentRate);
                    insertRate.setString(2, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                    insertRate.setInt(3, currentUserId);
                    insertRate.executeUpdate();

                    JOptionPane.showMessageDialog(frame, "Rate updated successfully!");
                } catch (NumberFormatException ex) {
                    JOptionPane.showMessageDialog(frame, "Invalid rate");
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
        });
        topPanel.add(changeRateBtn);

        topPanel.add(rateLabel);

        mainPanel.add(topPanel, BorderLayout.NORTH);

        // Center panel
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        splitPane.setResizeWeight(0.4);

        // Bills list
        JPanel billsListPanel = new JPanel(new BorderLayout(5, 5));
        billsListPanel.setBorder(BorderFactory.createTitledBorder("Bills (Click to Select)"));
        billsListPanel.setBackground(Color.WHITE);
        billsListPanel.setOpaque(true);
        
        DefaultListModel<String> billListModel = new DefaultListModel<>();
        JList<String> billList = new JList<>(billListModel);
        billList.setFont(new Font("Monospaced", Font.PLAIN, 11));
        billList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        billList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && billList.getSelectedValue() != null) {
                String selected = billList.getSelectedValue();
                selectedBillId = extractIdFromLine(selected, "ID:");
                loadBillDetailsForAdmin(selectedBillId, frame);
            }
        });
        
        billsListPanel.add(new JScrollPane(billList), BorderLayout.CENTER);

        // Add Delete Bill button for admin
        JButton adminDeleteBillBtn = new JButton("Delete Selected Bill");
        adminDeleteBillBtn.setBackground(new Color(180, 50, 50));
        adminDeleteBillBtn.setForeground(Color.WHITE);
        adminDeleteBillBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                int confirm = JOptionPane.showConfirmDialog(frame, 
                    "Are you sure you want to delete this bill?", 
                    "Confirm Delete", 
                    JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    deleteBillAsAdmin(selectedBillId, frame);
                    loadAdminBills(frame);
                    selectedBillId = -1;
                }
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill to delete");
            }
        });
        billsListPanel.add(adminDeleteBillBtn, BorderLayout.SOUTH);

        // Right panel
        JPanel rightPanel = new JPanel(new GridLayout(2, 1, 5, 5));

        // Bill details
        JPanel billDetailsPanel = new JPanel(new BorderLayout(5, 5));
        billDetailsPanel.setBorder(BorderFactory.createTitledBorder("Selected Bill Details"));
        
        JTextArea billDetailsArea = new JTextArea();
        billDetailsArea.setEditable(false);
        billDetailsArea.setFont(new Font("Monospaced", Font.PLAIN, 12));
        billDetailsPanel.add(new JScrollPane(billDetailsArea), BorderLayout.CENTER);

        JPanel billActionsPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        
        JButton viewPhotoBtn = new JButton("View Photo");
        viewPhotoBtn.setBackground(new Color(128, 128, 140));
        viewPhotoBtn.setForeground(Color.WHITE);
        viewPhotoBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                viewPhoto(selectedBillId);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        JButton approveBtn = new JButton("Approve");
        approveBtn.setBackground(new Color(210, 180, 140));
        approveBtn.setForeground(Color.BLACK); // for light backgrounds
        approveBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                approveBill(selectedBillId, frame);
                loadAdminBills(frame);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
                JButton rejectBtn = new JButton("Reject");
        rejectBtn.setBackground(new Color(128, 128, 140));
        rejectBtn.setForeground(Color.WHITE);
        rejectBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                rejectBill(selectedBillId, frame);
                loadAdminBills(frame);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        JButton markPaidBtn = new JButton("Mark as Paid");
        markPaidBtn.setBackground(new Color(34, 139, 34)); // Green color for paid
        markPaidBtn.setForeground(Color.WHITE);
        markPaidBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                markAsPaid(selectedBillId, frame);
                loadAdminBills(frame);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        JButton markUnpaidBtn = new JButton("Mark as Unpaid");
        markUnpaidBtn.setBackground(new Color(220, 20, 60)); // Red color for unpaid
        markUnpaidBtn.setForeground(Color.WHITE);
        markUnpaidBtn.addActionListener(e -> {
            if (selectedBillId > 0) {
                markAsUnpaid(selectedBillId, frame);
                loadAdminBills(frame);
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a bill first");
            }
        });
        
        billActionsPanel.add(markPaidBtn);
        billActionsPanel.add(markUnpaidBtn);



        
        billActionsPanel.add(viewPhotoBtn);
        billActionsPanel.add(approveBtn);
        billActionsPanel.add(rejectBtn);
        billDetailsPanel.add(billActionsPanel, BorderLayout.SOUTH);

        // User management
        JPanel userMgmtPanel = new JPanel(new BorderLayout(5, 5));
        userMgmtPanel.setBorder(BorderFactory.createTitledBorder("User Management (Click to Select)"));
        userMgmtPanel.setBackground(Color.WHITE);
        userMgmtPanel.setOpaque(true);
        
        DefaultListModel<String> userListModel = new DefaultListModel<>();
        JList<String> userList = new JList<>(userListModel);
        userList.setFont(new Font("Monospaced", Font.PLAIN, 12));
        userList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        
        userList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && userList.getSelectedValue() != null) {
                String selected = userList.getSelectedValue();
                selectedUserIdInAdmin = extractIdFromLine(selected, "");
            }
        });
        
        userMgmtPanel.add(new JScrollPane(userList), BorderLayout.CENTER);

        JButton deleteUserBtn = new JButton("Delete Selected User");
        deleteUserBtn.setBackground(new Color(180, 50, 50));
        deleteUserBtn.setForeground(Color.WHITE);
        deleteUserBtn.addActionListener(e -> {
            if (selectedUserIdInAdmin > 0) {
                deleteUser(selectedUserIdInAdmin, frame);
                loadUserManagement(frame);
                selectedUserIdInAdmin = -1;
            } else {
                JOptionPane.showMessageDialog(frame, "Please select a user first");
            }
        });
        userMgmtPanel.add(deleteUserBtn, BorderLayout.SOUTH);

        rightPanel.add(billDetailsPanel);
        rightPanel.add(userMgmtPanel);

        splitPane.setLeftComponent(billsListPanel);
        splitPane.setRightComponent(rightPanel);
        mainPanel.add(splitPane, BorderLayout.CENTER);

        // Bottom panel
        JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 5));
        JButton logoutBtn = new JButton("Logout");
        logoutBtn.setBackground(new Color(128, 128, 128));
        logoutBtn.setForeground(Color.WHITE);
        logoutBtn.addActionListener(e -> {
            frame.dispose();
            showLoginWindow();
        });
        bottomPanel.add(logoutBtn);

        mainPanel.add(bottomPanel, BorderLayout.SOUTH);

        frame.add(mainPanel);
        frame.getContentPane().setBackground(new Color(248, 248, 248));  // Light grey background
        mainPanel.setBackground(new Color(248, 248, 248));
        frame.setVisible(true);

        // Load initial data
        loadAdminBills(frame);
        loadUserManagement(frame);
    } 
    // Helper method to extract ID from list line
    private static int extractIdFromLine(String line, String prefix) {
        try {
            if (prefix.isEmpty()) {
                // For user list: "5 | username | USER"
                String idPart = line.substring(0, line.indexOf("|")).trim();
                return Integer.parseInt(idPart);
            } else {
                // For bills/notifications: "ID:24 | ..."
                int startIdx = line.indexOf(prefix) + prefix.length();
                int endIdx = line.indexOf("|", startIdx);
                if (endIdx == -1) endIdx = line.indexOf(" ", startIdx);
                if (endIdx == -1) endIdx = line.length();
                String idStr = line.substring(startIdx, endIdx).trim();
                return Integer.parseInt(idStr);
            }
        } catch (Exception e) {
            return -1;
        }
    }

    private static void loadPreviousReading(JTextField prevReadingField) {
        try {
            PreparedStatement pstmt = conn.prepareStatement(
                    "SELECT current_reading FROM bills " +
                    "WHERE user_id = ? AND status = 'APPROVED' " +
                    "ORDER BY id DESC LIMIT 1");
            pstmt.setInt(1, currentUserId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                prevReadingField.setText(String.format("%.1f", rs.getDouble("current_reading")));
            } else {
                prevReadingField.setText("0.0");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            prevReadingField.setText("0.0");
        }
    }

    private static void loadUserBills(DefaultListModel<String> listModel) {
        try {
            listModel.clear();
            
            PreparedStatement pstmt = conn.prepareStatement(
                    "SELECT id, month, previous_reading, current_reading, consumption, " +
                    "amount, status, submission_date " +
                    "FROM bills WHERE user_id = ? AND status = 'APPROVED' ORDER BY id DESC");
            pstmt.setInt(1, currentUserId);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String line = String.format("ID:%d | Month:%s | Prev:%.1f | Curr:%.1f | Units:%.1f | Amt:₹%.2f | %s",
                        rs.getInt("id"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        rs.getDouble("amount"),
                        rs.getString("status"));
                listModel.addElement(line);
            }
            
            if (listModel.isEmpty()) {
                listModel.addElement("No bills found. Submit your first bill request!");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void loadPendingBills(DefaultListModel<String> listModel) {
        try {
            listModel.clear();
            
            PreparedStatement pstmt = conn.prepareStatement(
                    "SELECT id, month, previous_reading, current_reading, consumption, status, submission_date " +
                    "FROM bills WHERE user_id = ? AND status = 'PENDING' ORDER BY id DESC");
            pstmt.setInt(1, currentUserId);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                String line = String.format("ID:%d | Month:%s | Prev:%.1f | Curr:%.1f | Units:%.1f | %s",
                        rs.getInt("id"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        rs.getString("status"));
                listModel.addElement(line);
            }
            
            if (listModel.isEmpty()) {
                listModel.addElement("No pending bills.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
    private static void showRateHistory(JFrame parent) {
    JDialog dialog = new JDialog(parent, "Rate History", true);
    dialog.setSize(600, 400);
    dialog.setLocationRelativeTo(parent);
    JPanel panel = new JPanel(new BorderLayout());
    DefaultTableModel model = new DefaultTableModel(new String[]{"ID", "Rate", "Date", "Admin"}, 0);
    JTable table = new JTable(model);
    try {
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("SELECT r.id, r.rate, r.date, u.username FROM rates r JOIN users u ON r.admin_id = u.id ORDER BY r.date DESC");
        while (rs.next()) {
            model.addRow(new Object[]{rs.getInt("id"), rs.getDouble("rate"), rs.getString("date"), rs.getString("username")});
        }
    } catch (SQLException e) {
        e.printStackTrace();
    }
    panel.add(new JScrollPane(table), BorderLayout.CENTER);
    JPanel btnPanel = new JPanel(new FlowLayout());
    JButton addBtn = new JButton("Add Rate");
    addBtn.addActionListener(e -> {
        String input = JOptionPane.showInputDialog(dialog, "Enter new rate:");
        if (input != null) {
            try {
                double rate = Double.parseDouble(input);
                PreparedStatement pstmt = conn.prepareStatement("INSERT INTO rates (rate, date, admin_id) VALUES (?, ?, ?)");
                pstmt.setDouble(1, rate);
                pstmt.setString(2, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
                pstmt.setInt(3, currentUserId);
                pstmt.executeUpdate();
                model.setRowCount(0);
                Statement stmt = conn.createStatement();
                ResultSet rs = stmt.executeQuery("SELECT r.id, r.rate, r.date, u.username FROM rates r JOIN users u ON r.admin_id = u.id ORDER BY r.date DESC");
                while (rs.next()) {
                    model.addRow(new Object[]{rs.getInt("id"), rs.getDouble("rate"), rs.getString("date"), rs.getString("username")});
                }
                JOptionPane.showMessageDialog(dialog, "Rate added");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog, "Error: " + ex.getMessage());
            }
        }
    });
    JButton deleteBtn = new JButton("Delete Selected");
    deleteBtn.addActionListener(e -> {
        int row = table.getSelectedRow();
        if (row >= 0) {
            int id = (int) model.getValueAt(row, 0);
            try {
                PreparedStatement pstmt = conn.prepareStatement("DELETE FROM rates WHERE id = ?");
                pstmt.setInt(1, id);
                pstmt.executeUpdate();
                model.removeRow(row);
                JOptionPane.showMessageDialog(dialog, "Rate deleted");
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(dialog, "Error: " + ex.getMessage());
            }
        } else {
            JOptionPane.showMessageDialog(dialog, "Please select a rate");
        }
    });
    btnPanel.add(addBtn);
    btnPanel.add(deleteBtn);
    panel.add(btnPanel, BorderLayout.SOUTH);
    dialog.add(panel);
    dialog.setVisible(true);
}

    private static void loadAdminBills(JFrame frame) {
        try {
            Component[] components = ((JPanel)frame.getContentPane().getComponent(0)).getComponents();
            JSplitPane splitPane = null;
            for (Component comp : components) {
                if (comp instanceof JSplitPane) {
                    splitPane = (JSplitPane) comp;
                    break;
                }
            }
            
            if (splitPane == null) return;
            
            JPanel billsListPanel = (JPanel) splitPane.getLeftComponent();
            JScrollPane scrollPane = (JScrollPane) billsListPanel.getComponent(0);
            // FIX: Get the JList from the scrollPane's viewport
            @SuppressWarnings("unchecked")
            JList<String> billList = (JList<String>) scrollPane.getViewport().getView();
            DefaultListModel<String> listModel = (DefaultListModel<String>) billList.getModel();

            listModel.clear();

            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(
                    "SELECT id, username, month, previous_reading, current_reading, " +
                    "consumption, amount, status FROM bills ORDER BY id DESC");

            while (rs.next()) {
                String line = String.format("ID:%d | User:%s | Month:%s | Prev:%.1f | Curr:%.1f | Units:%.1f | Amt:₹%.2f | %s",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        rs.getDouble("amount"),
                        rs.getString("status"));
                listModel.addElement(line);
            }

            if (listModel.isEmpty()) {
                listModel.addElement("No bills in the system yet.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void loadBillDetailsForUser(int billId, JFrame frame) {
        // This is just to highlight selection, details shown on "View Selected Bill" button
    }

    private static void loadBillDetailsForAdmin(int billId, JFrame frame) {
        try {
            Component[] components = ((JPanel)frame.getContentPane().getComponent(0)).getComponents();
            JSplitPane splitPane = null;
            for (Component comp : components) {
                if (comp instanceof JSplitPane) {
                    splitPane = (JSplitPane) comp;
                    break;
                }
            }
            
            if (splitPane == null) return;
            
            JPanel rightPanel = (JPanel) splitPane.getRightComponent();
            JPanel billDetailsPanel = (JPanel) rightPanel.getComponent(0);
            JScrollPane scrollPane = (JScrollPane) billDetailsPanel.getComponent(0);
            JTextArea detailsArea = (JTextArea) scrollPane.getViewport().getView();

            PreparedStatement pstmt = conn.prepareStatement(
                    "SELECT b.*, u.id as user_id FROM bills b " +
                    "JOIN users u ON b.user_id = u.id WHERE b.id = ?");
            pstmt.setInt(1, billId);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                StringBuilder sb = new StringBuilder();
                sb.append("════════════════════════════════════════\n");
                sb.append("          BILL DETAILS\n");
                sb.append("════════════════════════════════════════\n\n");
                sb.append(String.format("Bill ID:           %d\n", rs.getInt("id")));
                sb.append(String.format("User ID:           %d\n", rs.getInt("user_id")));
                sb.append(String.format("Username:          %s\n", rs.getString("username")));
                sb.append(String.format("Month:             %s\n", rs.getString("month")));
                sb.append(String.format("Previous Reading:  %.2f units\n", rs.getDouble("previous_reading")));
                sb.append(String.format("Current Reading:   %.2f units\n", rs.getDouble("current_reading")));
                sb.append(String.format("Consumption:       %.2f units\n", rs.getDouble("consumption")));
                sb.append(String.format("Amount:            ₹%.2f\n", rs.getDouble("amount")));
                sb.append(String.format("Status:            %s\n", rs.getString("status")));
                sb.append(String.format("Submission Date:   %s\n", 
                        rs.getString("submission_date") != null ? rs.getString("submission_date") : "N/A"));
                sb.append(String.format("Photo:             %s\n", 
                        rs.getString("photo_path") != null ? "Available" : "Not uploaded"));
                sb.append("\n════════════════════════════════════════\n");
                
                detailsArea.setText(sb.toString());
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void loadUserManagement(JFrame frame) {
        try {
            Component[] components = ((JPanel)frame.getContentPane().getComponent(0)).getComponents();
            JSplitPane splitPane = null;
            for (Component comp : components) {
                if (comp instanceof JSplitPane) {
                    splitPane = (JSplitPane) comp;
                    break;
                }
            }
            
            if (splitPane == null) return;
            
            JPanel rightPanel = (JPanel) splitPane.getRightComponent();
            JPanel userMgmtPanel = (JPanel) rightPanel.getComponent(1);
            JScrollPane scrollPane = (JScrollPane) userMgmtPanel.getComponent(0);
            @SuppressWarnings("unchecked")
            JList<String> userList = (JList<String>) scrollPane.getViewport().getView();
            DefaultListModel<String> listModel = (DefaultListModel<String>) userList.getModel();
            
            listModel.clear();

            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery("SELECT id, username, role FROM users ORDER BY id");

            while (rs.next()) {
                String line = String.format("%d | %s | %s",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("role"));
                listModel.addElement(line);
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static void loadNotifications(DefaultListModel<String> listModel) {
        try {
            listModel.clear();

            // Show pending bills as notifications
            PreparedStatement pendingStmt = conn.prepareStatement(
                "SELECT id, previous_reading, current_reading, month, photo_path FROM bills " +
                "WHERE user_id = ? AND status = 'PENDING' ORDER BY id DESC"
            );
            pendingStmt.setInt(1, currentUserId);
            ResultSet pendingRs = pendingStmt.executeQuery();
            while (pendingRs.next()) {
                int id = pendingRs.getInt("id");
                String msg = String.format(
                    "Pending Bill - ID:%d | Prev:%.1f | Curr:%.1f | Month:%s | [View Photo]",
                    id,
                    pendingRs.getDouble("previous_reading"),
                    pendingRs.getDouble("current_reading"),
                    pendingRs.getString("month")
                );
                listModel.addElement(msg);
            }

            // Show other notifications
            PreparedStatement pstmt = conn.prepareStatement(
                "SELECT id, message, timestamp FROM notifications " +
                "WHERE user_id = ? ORDER BY id DESC"
            );
            pstmt.setInt(1, currentUserId);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String line = String.format("ID:%d | %s | %s",
                        rs.getInt("id"),
                        rs.getString("timestamp"),
                        rs.getString("message"));
                listModel.addElement(line);
            }

            if (listModel.isEmpty()) {
                listModel.addElement("No notifications yet.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private static String uploadMeterPhoto() {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
                "Image files", "jpg", "jpeg", "png", "gif"));
        
        if (fileChooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            File selectedFile = fileChooser.getSelectedFile();
            try {
                File photoDir = new File("meter_photos");
                if (!photoDir.exists()) {
                    photoDir.mkdir();
                }
                
                String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
                String newFileName = currentUser + "_" + timestamp + "_" + selectedFile.getName();
                File destFile = new File(photoDir, newFileName);
                
                java.nio.file.Files.copy(selectedFile.toPath(), destFile.toPath(), 
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                
                return destFile.getPath();
            } catch (Exception e) {
                e.printStackTrace();
                JOptionPane.showMessageDialog(null, "Failed to upload photo: " + e.getMessage());
            }
        }
        return null;
    }

    private static void submitBillRequest(double prevReading, double currReading, String month, String photoPath, JFrame frame) {
        try {
            double consumption = currReading - prevReading;
            double amount = consumption * currentRate;
            
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            
            PreparedStatement pstmt = conn.prepareStatement(
                    "INSERT INTO bills (user_id, username, previous_reading, current_reading, " +
                    "consumption, amount, month, status, photo_path, submission_date) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)");
            pstmt.setInt(1, currentUserId);
            pstmt.setString(2, currentUser);
            pstmt.setDouble(3, prevReading);
            pstmt.setDouble(4, currReading);
            pstmt.setDouble(5, consumption);
            pstmt.setDouble(6, amount);
            pstmt.setString(7, month);
            pstmt.setString(8, photoPath);
            pstmt.setString(9, timestamp);
            pstmt.executeUpdate();
            
            PreparedStatement notifStmt = conn.prepareStatement(
                    "INSERT INTO notifications (user_id, message, timestamp, seen) VALUES (?, ?, ?, 0)");
            notifStmt.setInt(1, currentUserId);
            notifStmt.setString(2, "Your bill request is submitted.");
            notifStmt.setString(3, timestamp);
            notifStmt.executeUpdate();
            
            JOptionPane.showMessageDialog(frame, 
                    String.format("Bill submitted successfully!\nConsumption: %.2f units\nAmount: ₹%.2f", consumption, amount));
            
            // Reload bills
            Component[] components = ((JPanel)((JPanel)frame.getContentPane().getComponent(0))
                    .getComponent(1)).getComponents();
            JSplitPane splitPane = (JSplitPane) components[0];
            JPanel billsPanel = (JPanel) splitPane.getLeftComponent();
            JScrollPane scrollPane = (JScrollPane) billsPanel.getComponent(0);
            @SuppressWarnings("unchecked")
            JList<String> billList = (JList<String>) scrollPane.getViewport().getView();
            DefaultListModel<String> billListModel = (DefaultListModel<String>) billList.getModel();
            loadUserBills(billListModel);
            
            // Reload notifications
            JPanel notifPanel = (JPanel) splitPane.getRightComponent();
            JScrollPane notifScrollPane = (JScrollPane) notifPanel.getComponent(0);
            @SuppressWarnings("unchecked")
            JList<String> notifList = (JList<String>) notifScrollPane.getViewport().getView();
            DefaultListModel<String> notifListModel = (DefaultListModel<String>) notifList.getModel();
            loadNotifications(notifListModel);
            
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to submit bill: " + e.getMessage());
        }
    }

    private static void approveBill(int billId, JFrame frame) {
        try {
            // Check if already processed
            PreparedStatement checkStmt = conn.prepareStatement("SELECT status, consumption FROM bills WHERE id = ?");
            checkStmt.setInt(1, billId);
            ResultSet rs = checkStmt.executeQuery();
            
            if (rs.next()) {
                String status = rs.getString("status");
                if (!status.equals("PENDING")) {
                    JOptionPane.showMessageDialog(frame, "Bill already " + status.toLowerCase());
                    return;
                }
                
                double consumption = rs.getDouble("consumption");
                double amount = consumption * currentRate;
                
                PreparedStatement pstmt = conn.prepareStatement(
                        "UPDATE bills SET status = 'APPROVED', amount = ? WHERE id = ?");
                pstmt.setDouble(1, amount);
                pstmt.setInt(2, billId);
                pstmt.executeUpdate();
                
                PreparedStatement getBill = conn.prepareStatement("SELECT user_id FROM bills WHERE id = ?");
                getBill.setInt(1, billId);
                ResultSet billRs = getBill.executeQuery();
                
                if (billRs.next()) {
                    int userId = billRs.getInt("user_id");
                    String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                    
                    PreparedStatement notifStmt = conn.prepareStatement(
                            "INSERT INTO notifications (user_id, message, timestamp, seen) VALUES (?, ?, ?, 0)");
                    notifStmt.setInt(1, userId);
                    notifStmt.setString(2, "Your bill (ID:" + billId + ") is approved.");
                    notifStmt.setString(3, timestamp);
                    notifStmt.executeUpdate();

                    // Remove notification for this bill if it exists
                    PreparedStatement delNotif = conn.prepareStatement(
                         "DELETE FROM notifications WHERE user_id = ? AND message LIKE ?");
                         delNotif.setInt(1, userId);
                         delNotif.setString(2, "%Bill " + billId + "%");
                         delNotif.executeUpdate();
                }
                
                JOptionPane.showMessageDialog(frame, "Bill approved successfully!");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to approve bill: " + e.getMessage());
        }
    }

    private static void rejectBill(int billId, JFrame frame) {
        try {
            // Check if already processed
            PreparedStatement checkStmt = conn.prepareStatement("SELECT status FROM bills WHERE id = ?");
            checkStmt.setInt(1, billId);
            ResultSet rs = checkStmt.executeQuery();
            
            if (rs.next()) {
                String status = rs.getString("status");
                if (!status.equals("PENDING")) {
                    JOptionPane.showMessageDialog(frame, "Bill already " + status.toLowerCase());
                    return;
                }
                
                PreparedStatement pstmt = conn.prepareStatement("UPDATE bills SET status = 'REJECTED' WHERE id = ?");
                pstmt.setInt(1, billId);
                pstmt.executeUpdate();
                
                PreparedStatement getBill = conn.prepareStatement("SELECT user_id FROM bills WHERE id = ?");
                getBill.setInt(1, billId);
                ResultSet billRs = getBill.executeQuery();
                
                if (billRs.next()) {
                    int userId = billRs.getInt("user_id");
                    String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                    
                    PreparedStatement notifStmt = conn.prepareStatement(
                            "INSERT INTO notifications (user_id, message, timestamp, seen) VALUES (?, ?, ?, 0)");
                    notifStmt.setInt(1, userId);
                    notifStmt.setString(2, "Admin rejected your reading for Bill " + billId + ".");
                    notifStmt.setString(3, timestamp);
                    notifStmt.executeUpdate();

                    // Remove notification for this bill if it exists
                    PreparedStatement delNotif = conn.prepareStatement(
                        "DELETE FROM notifications WHERE user_id = ? AND message LIKE ?");
                        delNotif.setInt(1, userId);
                        delNotif.setString(2, "%Bill " + billId + "%");
                        delNotif.executeUpdate();
                }
                
                JOptionPane.showMessageDialog(frame, "Bill rejected!");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to reject bill: " + e.getMessage());
        }
    }

    private static void markAsPaid(int billId, JFrame frame) {
        try {
            // Check current status
            PreparedStatement checkStmt = conn.prepareStatement("SELECT status FROM bills WHERE id = ?");
            checkStmt.setInt(1, billId);
            ResultSet rs = checkStmt.executeQuery();
            
            if (rs.next()) {
                String status = rs.getString("status");
                if (status.equals("PAID")) {
                    JOptionPane.showMessageDialog(frame, "Bill is already marked as paid");
                    return;
                }
                
                PreparedStatement pstmt = conn.prepareStatement("UPDATE bills SET status = 'PAID' WHERE id = ?");
                pstmt.setInt(1, billId);
                pstmt.executeUpdate();
                
                PreparedStatement getBill = conn.prepareStatement("SELECT user_id FROM bills WHERE id = ?");
                getBill.setInt(1, billId);
                ResultSet billRs = getBill.executeQuery();
                
                if (billRs.next()) {
                    int userId = billRs.getInt("user_id");
                    String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                    
                    PreparedStatement notifStmt = conn.prepareStatement(
                            "INSERT INTO notifications (user_id, message, timestamp, seen) VALUES (?, ?, ?, 0)");
                    notifStmt.setInt(1, userId);
                    notifStmt.setString(2, "Your bill (ID:" + billId + ") has been marked as paid.");
                    notifStmt.setString(3, timestamp);
                    notifStmt.executeUpdate();
                }
                
                JOptionPane.showMessageDialog(frame, "Bill marked as paid!");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to mark bill as paid: " + e.getMessage());
        }
    }

    private static void markAsUnpaid(int billId, JFrame frame) {
        try {
            // Check current status
            PreparedStatement checkStmt = conn.prepareStatement("SELECT status FROM bills WHERE id = ?");
            checkStmt.setInt(1, billId);
            ResultSet rs = checkStmt.executeQuery();
            
            if (rs.next()) {
                String status = rs.getString("status");
                if (status.equals("UNPAID")) {
                    JOptionPane.showMessageDialog(frame, "Bill is already marked as unpaid");
                    return;
                }
                
                PreparedStatement pstmt = conn.prepareStatement("UPDATE bills SET status = 'UNPAID' WHERE id = ?");
                pstmt.setInt(1, billId);
                pstmt.executeUpdate();
                
                PreparedStatement getBill = conn.prepareStatement("SELECT user_id FROM bills WHERE id = ?");
                getBill.setInt(1, billId);
                ResultSet billRs = getBill.executeQuery();
                
                if (billRs.next()) {
                    int userId = billRs.getInt("user_id");
                    String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                    
                    PreparedStatement notifStmt = conn.prepareStatement(
                            "INSERT INTO notifications (user_id, message, timestamp, seen) VALUES (?, ?, ?, 0)");
                    notifStmt.setInt(1, userId);
                    notifStmt.setString(2, "Your bill (ID:" + billId + ") has been marked as unpaid.");
                    notifStmt.setString(3, timestamp);
                    notifStmt.executeUpdate();
                }
                
                JOptionPane.showMessageDialog(frame, "Bill marked as unpaid!");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to mark bill as unpaid: " + e.getMessage());
        }
    }

    private static void searchBills(String billId, String userId, String month, JFrame frame) {
        try {
            Component[] components = ((JPanel)frame.getContentPane().getComponent(0)).getComponents();
            JSplitPane splitPane = null;
            for (Component comp : components) {
                if (comp instanceof JSplitPane) {
                    splitPane = (JSplitPane) comp;
                    break;
                }
            }
            
            if (splitPane == null) return;
            
            JPanel billsListPanel = (JPanel) splitPane.getLeftComponent();
            JScrollPane scrollPane = (JScrollPane) billsListPanel.getComponent(0);
            @SuppressWarnings("unchecked")
            JList<String> billList = (JList<String>) scrollPane.getViewport().getView();
            DefaultListModel<String> listModel = (DefaultListModel<String>) billList.getModel();

            StringBuilder query = new StringBuilder(
                    "SELECT id, username, month, previous_reading, current_reading, " +
                    "consumption, amount, status FROM bills WHERE 1=1");
            
            if (!billId.trim().isEmpty()) {
                query.append(" AND id = ").append(billId.trim());
            }
            if (!userId.trim().isEmpty()) {
                query.append(" AND user_id = ").append(userId.trim());
            }
            if (!month.trim().isEmpty()) {
                query.append(" AND month LIKE '%").append(month.trim()).append("%'");
            }
            query.append(" ORDER BY id DESC");

            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(query.toString());

            listModel.clear();
            
            while (rs.next()) {
                String line = String.format("ID:%d | User:%s | Month:%s | Prev:%.1f | Curr:%.1f | Units:%.1f | Amt:₹%.2f | %s",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        rs.getDouble("amount"),
                        rs.getString("status"));
                listModel.addElement(line);
            }

            if (listModel.isEmpty()) {
                listModel.addElement("No bills found matching search criteria.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Search failed: " + e.getMessage());
        }
    }

    private static void searchBillsUnified(String search, JFrame frame) {
        try {
            Component[] components = ((JPanel)frame.getContentPane().getComponent(0)).getComponents();
            JSplitPane splitPane = null;
            for (Component comp : components) {
                if (comp instanceof JSplitPane) {
                    splitPane = (JSplitPane) comp;
                    break;
                }
            }
            if (splitPane == null) return;
            JPanel billsListPanel = (JPanel) splitPane.getLeftComponent();
            JScrollPane scrollPane = (JScrollPane) billsListPanel.getComponent(0);
            @SuppressWarnings("unchecked")
            JList<String> billList = (JList<String>) scrollPane.getViewport().getView();
            DefaultListModel<String> listModel = (DefaultListModel<String>) billList.getModel();

            String query = "SELECT id, username, month, previous_reading, current_reading, " +
                    "consumption, amount, status FROM bills WHERE " +
                    "CAST(id AS TEXT) LIKE ? OR username LIKE ? OR month LIKE ? OR status LIKE ? ORDER BY id DESC";
            PreparedStatement pstmt = conn.prepareStatement(query);
            for (int i = 1; i <= 4; i++) pstmt.setString(i, "%" + search + "%");
            ResultSet rs = pstmt.executeQuery();

            listModel.clear();
            while (rs.next()) {
                String line = String.format("ID:%d | User:%s | Month:%s | Prev:%.1f | Curr:%.1f | Units:%.1f | Amt:₹%.2f | %s",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        rs.getDouble("amount"),
                        rs.getString("status"));
                listModel.addElement(line);
            }
            if (listModel.isEmpty()) {
                listModel.addElement("No bills found matching search.");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Search failed: " + e.getMessage());
        }
    }

    private static void viewBillDetails(int billId) {
        try {
            PreparedStatement pstmt = conn.prepareStatement("SELECT * FROM bills WHERE id = ?");
            pstmt.setInt(1, billId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                String billContent = String.format(
                        "════════════════════════════════════════\n" +
                        "        WATER BILL DETAILS\n" +
                        "════════════════════════════════════════\n\n" +
                        "Bill ID:           %d\n" +
                        "Username:          %s\n" +
                        "Month:             %s\n" +
                        "Previous Reading:  %.2f units\n" +
                        "Current Reading:   %.2f units\n" +
                        "Consumption:       %.2f units\n" +
                        "Rate per Unit:     ₹%.2f\n" +
                        "Total Amount:      ₹%.2f\n" +
                        "Status:            %s\n" +
                        "Submission Date:   %s\n\n" +
                        "════════════════════════════════════════\n" +
                        "Thank you for your payment!\n" +
                        "════════════════════════════════════════\n",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        currentRate,
                        rs.getDouble("amount"),
                        rs.getString("submission_date"));
                
                String fileName = "Bill_" + rs.getInt("id") + ".txt";
                FileWriter fw = new FileWriter(fileName);
                fw.write(billContent);
                fw.close();
                JOptionPane.showMessageDialog(null, "Bill printed to: " + fileName);
            } else {
                JOptionPane.showMessageDialog(null, "No approved bills found");
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error printing bill: " + e.getMessage());
        }
    }

    private static void viewPhoto(int billId) {
        try {
            PreparedStatement pstmt = conn.prepareStatement("SELECT photo_path FROM bills WHERE id = ?");
            pstmt.setInt(1, billId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next() && rs.getString("photo_path") != null) {
                String photoPath = rs.getString("photo_path");
                File photoFile = new File(photoPath);
                
                if (photoFile.exists()) {
                    BufferedImage img = ImageIO.read(photoFile);
                    
                    JDialog photoDialog = new JDialog();
                    photoDialog.setTitle("Meter Photo - Bill #" + billId);
                    photoDialog.setSize(800, 650);
                    photoDialog.setLocationRelativeTo(null);
                    photoDialog.setLayout(new BorderLayout());
                    
                    JLabel imageLabel = new JLabel();
                    JScrollPane scrollPane = new JScrollPane(imageLabel);
                    
                    JPanel controlPanel = new JPanel(new FlowLayout());
                    JSlider zoomSlider = new JSlider(50, 200, 100);
                    zoomSlider.setMajorTickSpacing(50);
                    zoomSlider.setPaintTicks(true);
                    zoomSlider.setPaintLabels(true);
                    
                    JButton fitBtn = new JButton("Fit to Window");
                    JButton resetBtn = new JButton("Reset Zoom");
                    
                    fitBtn.setBackground(new Color(210, 180, 140));
                    fitBtn.setForeground(Color.BLACK); // for light backgrounds
                    resetBtn.setBackground(new Color(128, 128, 128));
                    resetBtn.setForeground(Color.WHITE);
                    
                    final int[] originalWidth = {img.getWidth()};
                    final int[] originalHeight = {img.getHeight()};
                    
                    zoomSlider.addChangeListener(e -> {
                        int zoom = zoomSlider.getValue();
                        int newWidth = (originalWidth[0] * zoom) / 100;
                        int newHeight = (originalHeight[0] * zoom) / 100;
                        Image scaledImage = img.getScaledInstance(newWidth, newHeight, Image.SCALE_SMOOTH);
                        imageLabel.setIcon(new ImageIcon(scaledImage));
                    });
                    
                    fitBtn.addActionListener(e -> {
                        int panelWidth = scrollPane.getWidth() - 20;
                        int panelHeight = scrollPane.getHeight() - 20;
                        Image scaledImage = img.getScaledInstance(panelWidth, panelHeight, Image.SCALE_SMOOTH);
                        imageLabel.setIcon(new ImageIcon(scaledImage));
                    });
                    
                    resetBtn.addActionListener(e -> {
                        zoomSlider.setValue(100);
                    });
                    
                    controlPanel.add(new JLabel("Zoom:"));
                    controlPanel.add(zoomSlider);
                    controlPanel.add(fitBtn);
                    controlPanel.add(resetBtn);
                    
                    // Initial display
                    imageLabel.setIcon(new ImageIcon(img));
                    
                    photoDialog.add(scrollPane, BorderLayout.CENTER);
                    photoDialog.add(controlPanel, BorderLayout.SOUTH);
                    photoDialog.setVisible(true);
                } else {
                    JOptionPane.showMessageDialog(null, "Photo file not found at: " + photoPath);
                }
            } else {
                JOptionPane.showMessageDialog(null, "No photo uploaded for this bill");
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error viewing photo: " + e.getMessage());
        }
    }

    private static void printLastApprovedBill() {
        try {
            PreparedStatement pstmt = conn.prepareStatement(
                    "SELECT * FROM bills WHERE user_id = ? AND status = 'APPROVED' ORDER BY id DESC LIMIT 1");
            pstmt.setInt(1, currentUserId);
            ResultSet rs = pstmt.executeQuery();
            
            if (rs.next()) {
                String billContent = String.format(
                        "════════════════════════════════════════\n" +
                        "        WATER BILL RECEIPT\n" +
                        "════════════════════════════════════════\n\n" +
                        "Bill ID:           %d\n" +
                        "Username:          %s\n" +
                        "Month:             %s\n" +
                        "Previous Reading:  %.2f units\n" +
                        "Current Reading:   %.2f units\n" +
                        "Consumption:       %.2f units\n" +
                        "Rate per Unit:     ₹%.2f\n" +
                        "Total Amount:      ₹%.2f\n" +
                        "Status:            APPROVED\n" +
                        "Date:              %s\n\n" +
                        "════════════════════════════════════════\n" +
                        "Thank you for your payment!\n" +
                        "════════════════════════════════════════\n",
                        rs.getInt("id"),
                        rs.getString("username"),
                        rs.getString("month"),
                        rs.getDouble("previous_reading"),
                        rs.getDouble("current_reading"),
                        rs.getDouble("consumption"),
                        currentRate,
                        rs.getDouble("amount"),
                        rs.getString("submission_date"));
                
                String fileName = "Bill_" + rs.getInt("id") + ".txt";
                FileWriter fw = new FileWriter(fileName);
                fw.write(billContent);
                fw.close();
                JOptionPane.showMessageDialog(null, "Bill printed to: " + fileName);
            } else {
                JOptionPane.showMessageDialog(null, "No approved bills found");
            }
        } catch (Exception e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(null, "Error printing bill: " + e.getMessage());
        }
    }

    private static void deleteUserBill(int billId, JFrame frame) {
        try {
            int confirm = JOptionPane.showConfirmDialog(frame, 
                    "Are you sure you want to delete this bill?", 
                    "Confirm Delete", 
                    JOptionPane.YES_NO_OPTION);
            
            if (confirm == JOptionPane.YES_OPTION) {
                PreparedStatement pstmt = conn.prepareStatement("DELETE FROM bills WHERE id = ? AND user_id = ?");
                pstmt.setInt(1, billId);
                pstmt.setInt(2, currentUserId);
                int deleted = pstmt.executeUpdate();
                
                if (deleted > 0) {
                    JOptionPane.showMessageDialog(frame, "Bill deleted successfully");
                } else {
                    JOptionPane.showMessageDialog(frame, "Cannot delete bill (not found or not yours)");
                }
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Delete failed: " + e.getMessage());
        }
    }

    private static void deleteNotification(int notifId, JFrame frame) {
        try {
            PreparedStatement pstmt = conn.prepareStatement("DELETE FROM notifications WHERE id = ?");
            pstmt.setInt(1, notifId);
            pstmt.executeUpdate();
            JOptionPane.showMessageDialog(frame, "Notification deleted");
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Delete failed: " + e.getMessage());
        }
    }

    private static void deleteUser(int userId, JFrame frame) {
        try {
            PreparedStatement checkAdmin = conn.prepareStatement("SELECT role FROM users WHERE id = ?");
            checkAdmin.setInt(1, userId);
            ResultSet rs = checkAdmin.executeQuery();
            
            if (rs.next() && rs.getString("role").equals("ADMIN")) {
                JOptionPane.showMessageDialog(frame, "Cannot delete admin user");
                return;
            }
            
            int confirm = JOptionPane.showConfirmDialog(frame, 
                    "Delete this user and all their bills/notifications?", 
                    "Confirm Delete", 
                    JOptionPane.YES_NO_OPTION);
            
            if (confirm == JOptionPane.YES_OPTION) {
                PreparedStatement deleteBills = conn.prepareStatement("DELETE FROM bills WHERE user_id = ?");
                deleteBills.setInt(1, userId);
                deleteBills.executeUpdate();
                
                PreparedStatement deleteNotifs = conn.prepareStatement("DELETE FROM notifications WHERE user_id = ?");
                deleteNotifs.setInt(1, userId);
                deleteNotifs.executeUpdate();
                
                PreparedStatement deleteUser = conn.prepareStatement("DELETE FROM users WHERE id = ?");
                deleteUser.setInt(1, userId);
                deleteUser.executeUpdate();
                
                JOptionPane.showMessageDialog(frame, "User deleted successfully");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Failed to delete user: " + e.getMessage());
        }
    }
    // Add this method for admin bill deletion
    private static void deleteBillAsAdmin(int billId, JFrame frame) {
        try {
            PreparedStatement pstmt = conn.prepareStatement("DELETE FROM bills WHERE id = ?");
            pstmt.setInt(1, billId);
            int deleted = pstmt.executeUpdate();
            if (deleted > 0) {
                JOptionPane.showMessageDialog(frame, "Bill deleted successfully");
            } else {
                JOptionPane.showMessageDialog(frame, "Cannot delete bill (not found)");
            }
        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(frame, "Delete failed: " + e.getMessage());
        }
    }}