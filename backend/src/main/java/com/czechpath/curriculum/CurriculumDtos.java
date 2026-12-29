package com.czechpath.curriculum;

import java.util.List;

record CourseSummary(
        long id, String slug, String cefrCode, int sortOrder, String title, String description) {
}

record UnitSummary(long id, String slug, int sortOrder, String title, String description,
                   List<LessonSummary> lessons) {
}

record LessonSummary(long id, String slug, int sortOrder, String title, String objective,
                     boolean preview, int estimatedMinutes, String status) {
}

record CourseDetail(long id, String slug, String cefrCode, int sortOrder, String title,
                    String description, List<UnitSummary> units) {
}

record SectionDto(long id, String sectionType, int sortOrder, String title, String body) {
}

record VocabularyDto(long id, String czechText, String pronunciation, String czechExample,
                     String primaryText, String secondaryText, String audioUrl) {
}

record ExerciseDto(long id, String exerciseType, int sortOrder, String promptCzech,
                   String promptText, List<String> options, List<String> matchOptions,
                   String passage) {
}

record ExerciseAttemptHistory(long attemptId, long exerciseId, String exerciseType,
                             boolean correct, int scorePercent, int mistakeCount,
                             String attemptedAt) {
}

record LessonDetail(long id, String slug, String title, String objective, String summary,
                    boolean preview, boolean premiumLocked, int estimatedMinutes,
                    List<SectionDto> sections, List<VocabularyDto> vocabulary,
                    List<ExerciseDto> exercises) {
}

record ProgressResponse(long lessonId, String slug, String status, int attempts,
                        int xpEarned, boolean idempotent) {
}

record DashboardResponse(int completedLessons, int inProgressLessons, int xpEarned,
                        CourseSummary currentCourse, List<LessonSummary> continueLessons) {
}

record ExerciseSubmissionResponse(long attemptId, long exerciseId, boolean correct,
                                 int scorePercent, int mistakeCount, String feedback,
                                 String correctAnswer) {
}

record ValidationResult(boolean correct, int score, java.util.Map<String, Object> details) {
}
