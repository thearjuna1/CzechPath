package com.czechpath.curriculum;

import com.czechpath.language.LearningLanguage;
import java.util.List;

record CourseSummary(
        long id, String slug, String cefrCode, int sortOrder, String title, String description,
        String languageCode) {
}

record UnitSummary(long id, String slug, int sortOrder, String title, String description,
                   List<LessonSummary> lessons) {
}

record LessonSummary(long id, String slug, int sortOrder, String title, String objective,
                     boolean preview, int estimatedMinutes, String status) {
}

record CourseDetail(long id, String slug, String cefrCode, int sortOrder, String title,
                    String description, String languageCode, List<UnitSummary> units) {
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
                    List<ExerciseDto> exercises, TargetLanguageDto target) {
}

/** What the browser needs to show and speak the language a lesson teaches. */
record TargetLanguageDto(String code, String name, String nativeName, String direction,
                         String speechLocale, double speechRate, String wordSeparation) {
    static TargetLanguageDto of(LearningLanguage language) {
        return new TargetLanguageDto(language.code(), language.name(), language.nativeName(),
                language.direction(), language.speechLocale(), language.speechRate().doubleValue(),
                language.wordSeparation());
    }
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
