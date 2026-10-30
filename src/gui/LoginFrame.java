package gui;

import database.DatabaseManager;
import exceptions.AuthenticationException;
import models.*;
import services.FeedbackSystemEngine;

import javax.swing.*;
import java.awt.*;

public class LoginFrame extends JFrame {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;

    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JLabel messageLabel = new JLabel(" ");

    public LoginFrame(FeedbackSystemEngine engine, DatabaseManager db) {
        super("Student Feedback System");
        this.engine = engine;
        this.db = db;

        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JLabel title = new JLabel("STUDENT FEEDBACK SYSTEM", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));

        messageLabel.setForeground(new Color(180, 30, 30));
        messageLabel.setHorizontalAlignment(SwingConstants.CENTER);

        JButton loginButton = new JButton("Login");
        loginButton.addActionListener(e -> doLogin());
        getRootPane().setDefaultButton(loginButton);   // Enter key logs in

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 6, 6, 6);
        g.anchor = GridBagConstraints.WEST;

        g.gridx = 0; g.gridy = 0; form.add(new JLabel("Username:"), g);
        g.gridx = 1;              form.add(usernameField, g);
        g.gridx = 0; g.gridy = 1; form.add(new JLabel("Password:"), g);
        g.gridx = 1;              form.add(passwordField, g);
        g.gridx = 0; g.gridy = 2; g.gridwidth = 2; g.fill = GridBagConstraints.HORIZONTAL;
        form.add(loginButton, g);
        g.gridy = 3;
        JButton registerButton = new JButton("New student? Register");
        registerButton.addActionListener(e -> {
            if (AccountDialogs.registerStudent(this, engine, db)) {
                messageLabel.setText(" ");
            }
        });
        form.add(registerButton, g);
        g.gridy = 4;
        form.add(messageLabel, g);

        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBorder(BorderFactory.createEmptyBorder(20, 30, 20, 30));
        root.add(title, BorderLayout.NORTH);
        root.add(form, BorderLayout.CENTER);
        setContentPane(root);

        pack();
        setLocationRelativeTo(null);
    }

    /** Called by GuiMain when no administrator exists yet. Returns false if the setup was cancelled. */
    public boolean runFirstTimeSetup() {
        return AccountDialogs.setupFirstAdmin(null, engine, db);
    }

    private void doLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword()).trim();

        try {
            User user = engine.authenticate(username, password);

            // An upgraded admin that still has the old default/weak password must change it first.
            if (user instanceof Admin admin && db.mustChangePassword(admin.getUserId())
                    && !AccountDialogs.forcePasswordChange(this, db, admin)) {
                messageLabel.setText("A new password is required to continue.");
                passwordField.setText("");
                return;
            }

            // Polymorphism: open the dashboard that matches the runtime type of "user".
            JFrame dashboard = switch (user) {
                case Admin admin -> new AdminFrame(engine, db, admin, this::returnToLogin);
                case Faculty faculty -> new FacultyFrame(engine, db, faculty, this::returnToLogin);
                case Student student -> new StudentFrame(engine, db, student, this::returnToLogin);
                default -> null;
            };

            if (dashboard != null) {
                messageLabel.setText(" ");
                setVisible(false);
                dashboard.setVisible(true);
            }
        } catch (AuthenticationException e) {
            messageLabel.setText(e.getMessage());
            passwordField.setText("");
        }
    }

    private void returnToLogin() {
        usernameField.setText("");
        passwordField.setText("");
        setVisible(true);
        usernameField.requestFocusInWindow();
    }
}
