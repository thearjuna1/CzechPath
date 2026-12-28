package com.czechpath.auth;

public record AccountResponse(long id, String email, boolean emailVerified, String displayName,
                              String teachingLanguage, int dailyXpGoal, String timezone,
                              String voiceGender, String avatarUrl) {
    public static AccountResponse from(AppUser user) {
        return new AccountResponse(user.getId(), user.getEmail(), user.isEmailVerified(),
                user.getDisplayName(), user.getPreferences().getTeachingLanguage(),
                user.getPreferences().getDailyXpGoal(), user.getProfile().getTimezone(),
                user.getPreferences().getVoiceGender(),
                user.getProfile().getAvatarPath() == null ? null : "/api/users/me/avatar");
    }
}
