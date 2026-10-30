package models;


public class Admin extends User {

    public Admin(String userId, String name, String username, String password) {
        super(userId, name, username, password);
    }

    @Override
    public void displayDashboardHeader() {
        System.out.println("=================================");
        System.out.println("           ADMIN DASHBOARD");
        System.out.println("=================================");
    }

    @Override
    public String getRole() {
        return "Admin";
    }
}
