package com.czechpath.gamification;

import java.util.List;

record GamificationSnapshot(
        int totalXp,
        int level,
        int xpIntoLevel,
        int xpForNextLevel,
        int levelProgressPercent,
        int currentStreak,
        int longestStreak,
        int dailyXpGoal,
        int weeklyXpGoal,
        int weeklyXp,
        int lessonsCompleted,
        int exercisesCompleted,
        int accuracyPercent,
        List<CefrProgressDto> cefrProgress,
        List<AchievementDto> achievements,
        List<NotificationDto> notifications,
        int unreadNotifications,
        List<WeeklyActivityDto> weeklyActivity,
        String languageCode,
        List<LanguageProgressDto> languages) {
}

record LanguageProgressDto(String code, String name, String nativeName, int xp, int currentStreak,
                           int longestStreak, int lessonsCompleted) {
}

record CefrProgressDto(String code, int completed, int total, int percent) {
}

record AchievementDto(String code, String name, String description, String icon,
                      boolean unlocked, String unlockedAt) {
}

record NotificationDto(long id, String type, String title, String message,
                       boolean read, String createdAt) {
}

record WeeklyActivityDto(String date, int xp, int exercises, int lessons) {
}

record LeaderboardEntry(int rank, long userId, String displayName, int weeklyXp,
                        boolean isCurrentUser) {
}

record LeaderboardResponse(String weekStart, List<LeaderboardEntry> entries) {
}

record PrivacyUpdateRequest(boolean participate, String displayNameMode) {
}
