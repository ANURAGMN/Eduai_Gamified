package com.ncert7.aitutorandlab.di

import android.content.Context
import com.ncert7.aitutorandlab.data.local.database.EduAiDatabase
import com.ncert7.aitutorandlab.data.local.SharedPreferenceUtils
import com.ncert7.aitutorandlab.data.local.dao.ExamPlanDao
import com.ncert7.aitutorandlab.data.local.dao.GardenDao
import com.ncert7.aitutorandlab.data.local.dao.NotificationBudgetDao
import com.ncert7.aitutorandlab.data.local.dao.NotificationLogDao
import com.ncert7.aitutorandlab.data.local.dao.PlanTrialItemDao
import com.ncert7.aitutorandlab.data.local.dao.FriendDao
import com.ncert7.aitutorandlab.data.local.dao.GamificationDao
import com.ncert7.aitutorandlab.data.local.dao.LeagueDao
import com.ncert7.aitutorandlab.data.local.dao.ChapterAgentProgressDao
import com.ncert7.aitutorandlab.data.local.dao.ChapterDao
import com.ncert7.aitutorandlab.data.local.dao.ChapterNoteDao
import com.ncert7.aitutorandlab.data.local.dao.ConceptDao
import com.ncert7.aitutorandlab.data.local.dao.PdfNoteAnalyticsDao
import com.ncert7.aitutorandlab.data.local.dao.ProgressDao
import com.ncert7.aitutorandlab.data.local.dao.QuestDailyDao
import com.ncert7.aitutorandlab.data.local.dao.SessionDao
import com.ncert7.aitutorandlab.data.local.dao.StreakDao
import com.ncert7.aitutorandlab.data.local.dao.SimulationInteractionDao
import com.ncert7.aitutorandlab.data.local.dao.StudentDao
import com.ncert7.aitutorandlab.data.local.dao.SubjectDao
import com.ncert7.aitutorandlab.repository.StreakRepository
import com.ncert7.aitutorandlab.service.sync.FirebaseSyncManager
import com.ncert7.aitutorandlab.utils.StreakManager
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that provides database dependencies
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): EduAiDatabase {
        return EduAiDatabase.getInstance(context)
    }

    @Provides
    @Singleton
    fun provideConceptDao(database: EduAiDatabase): ConceptDao {
        return database.conceptDao()
    }

    @Provides
    @Singleton
    fun provideChapterDao(database: EduAiDatabase): ChapterDao {
        return database.chapterDao()
    }

    @Provides
    @Singleton
    fun provideSubjectDao(database: EduAiDatabase): SubjectDao {
        return database.subjectDao()
    }

    @Provides
    @Singleton
    fun provideStudentDao(database: EduAiDatabase): StudentDao {
        return database.studentDao()
    }

    @Provides
    @Singleton
    fun provideProgressDao(database: EduAiDatabase): ProgressDao {
        return database.progressDao()
    }

    @Provides
    @Singleton
    fun provideSharedPreferenceUtils(@ApplicationContext context: Context): SharedPreferenceUtils {
        return SharedPreferenceUtils(context)
    }

    @Provides
    @Singleton
    fun provideStreakDao(database: EduAiDatabase): StreakDao {
        return database.streakDao()
    }

    @Provides
    @Singleton
    fun provideChapterAgentProgressDao(database: EduAiDatabase): ChapterAgentProgressDao {
        return database.chapterAgentProgressDao()
    }

    @Provides
    @Singleton
    fun provideSimulationInteractionDao(database: EduAiDatabase): SimulationInteractionDao {
        return database.simulationInteractionDao()
    }

    @Provides
    @Singleton
    fun provideExamPlanDao(database: EduAiDatabase): ExamPlanDao {
        return database.examPlanDao()
    }

    @Provides
    @Singleton
    fun providePlanTrialItemDao(database: EduAiDatabase): PlanTrialItemDao {
        return database.planTrialItemDao()
    }

    @Provides
    @Singleton
    fun provideGamificationDao(database: EduAiDatabase): GamificationDao {
        return database.gamificationDao()
    }

    @Provides
    @Singleton
    fun provideQuestDailyDao(database: EduAiDatabase): QuestDailyDao {
        return database.questDailyDao()
    }

    @Provides
    @Singleton
    fun provideSessionDao(database: EduAiDatabase): SessionDao {
        return database.sessionDao()
    }

    @Provides
    @Singleton
    fun provideLeagueDao(database: EduAiDatabase): LeagueDao {
        return database.leagueDao()
    }

    @Provides
    @Singleton
    fun provideFriendDao(database: EduAiDatabase): FriendDao {
        return database.friendDao()
    }

    @Provides
    @Singleton
    fun provideTutorConfigDao(database: EduAiDatabase): com.ncert7.aitutorandlab.data.local.dao.TutorConfigDao {
        return database.tutorConfigDao()
    }

    @Provides
    @Singleton
    fun provideNotificationLogDao(database: EduAiDatabase): NotificationLogDao =
        database.notificationLogDao()

    @Provides
    @Singleton
    fun provideNotificationBudgetDao(database: EduAiDatabase): NotificationBudgetDao =
        database.notificationBudgetDao()

    @Provides
    @Singleton
    fun provideGardenDao(database: EduAiDatabase): GardenDao = database.gardenDao()

    @Provides
    @Singleton
    fun provideStreakManager(
        @ApplicationContext context: Context,
        streakRepository: StreakRepository,
        userId: String
    ): StreakManager {
        return StreakManager(
            context,
            streakRepository,
            userId
        )
    }

    @Provides
    @Singleton
    fun provideUserId(sharedPreferenceUtils: SharedPreferenceUtils): String {
        return sharedPreferenceUtils.getUserId()?.takeIf { it.isNotBlank() } ?: ""
    }

    @Provides
    @Singleton
    fun provideChapterNoteDao(db: EduAiDatabase): ChapterNoteDao = db.chapterNoteDao()

    @Provides
    @Singleton
    fun providePdfNoteAnalyticsDao(db: EduAiDatabase): PdfNoteAnalyticsDao = db.pdfNoteAnalyticsDao()

    @Provides
    @Singleton
    fun provideFirebaseSyncManager(
        subjectDao: SubjectDao,
        chapterDao: ChapterDao,
        conceptDao: ConceptDao,
        progressDao: ProgressDao,
        streakDao: StreakDao,
        chapterProgressDao: ChapterAgentProgressDao,
        chapterNoteDao: ChapterNoteDao,
        @ApplicationContext context: Context,
    ): FirebaseSyncManager =
        FirebaseSyncManager(
            firestore = FirebaseFirestore.getInstance(),
            subjectDao = subjectDao,
            chapterDao = chapterDao,
            conceptDao = conceptDao,
            progressDao = progressDao,
            streakDao = streakDao,
            chapterProgressDao = chapterProgressDao,
            chapterNoteDao = chapterNoteDao,
            context = context,
        )
}