package com.czechpath.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_preferences")
public class UserPreferences {
    @Id
    private Long userId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    @Column(name = "teaching_language", nullable = false, length = 2)
    private String teachingLanguage = "en";

    @Column(name = "daily_xp_goal", nullable = false)
    private int dailyXpGoal = 20;

    @Column(name = "voice_gender", nullable = false, length = 8)
    private String voiceGender = "FEMALE";

    protected UserPreferences() {
    }

    public UserPreferences(AppUser user) {
        this.user = user;
    }

    public void update(String teachingLanguage, int dailyXpGoal, String voiceGender) {
        this.teachingLanguage = teachingLanguage;
        this.dailyXpGoal = dailyXpGoal;
        this.voiceGender = voiceGender;
    }

    public String getTeachingLanguage() {
        return teachingLanguage;
    }

    public int getDailyXpGoal() {
        return dailyXpGoal;
    }

    public String getVoiceGender() {
        return voiceGender;
    }
}
