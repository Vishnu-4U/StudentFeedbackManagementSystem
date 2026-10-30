package models;

public record FeedbackPeriod(int id, String name, String startDate, String endDate, boolean open) {
    @Override
    public String toString() {
        return name + (open ? " (open)" : " (closed)");
    }
}
