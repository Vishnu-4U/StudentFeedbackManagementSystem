package interfaces;

import exceptions.DuplicateFeedbackException;
import exceptions.InvalidRatingException;
import java.util.List;
import models.Course;
import models.Faculty;
import models.Feedback;
import models.Student;


public interface FeedbackManageable {

    void submitFeedback(Student student, Course course,
                         int teachingRating, int materialRating, String comment)
            throws InvalidRatingException, DuplicateFeedbackException;

    List<Feedback> getFeedbackForFaculty(Faculty faculty);
}
