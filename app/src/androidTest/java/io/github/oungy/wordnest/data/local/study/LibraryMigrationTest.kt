package io.github.oungy.wordnest.data.local.study

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.domain.Rating
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryMigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "library-migration-v1.db"

    @After
    fun removeFixture() {
        context.deleteDatabase(name)
    }

    @Test
    fun versionOneRetiresOnlyTheUnansweredCardAndKeepsReviewAndMistake() = runBlocking {
        val today = LocalDate.ofEpochDay(100)
        createLegacyDatabase(1)
        val database = StudyDatabase.open(context, name)
        try {
            val study = StudyRepository(database, context.assets)
            val dashboard = study.dashboard(today)
            assertTrue(dashboard.selectedPackIds.isEmpty())
            assertEquals(2, dashboard.dailyLimit)
            assertTrue(dashboard.planPackIds.isEmpty())
            assertEquals(0, dashboard.pendingCount)
            assertEquals(1, dashboard.newCompleted)
            assertEquals(null, dashboard.nextNewWord)
            assertTrue(dashboard.packs.isEmpty())
            assertEquals("w1", study.dashboard(today.plusDays(1)).nextDueWord?.id)
            val library = LibraryRepository(database)
            val initial = library.snapshot()
            assertTrue(initial.notebooks.isEmpty())
            assertTrue(initial.words.single { it.word.id == "w1" }.mistaken)
            library.saveNotebook(null, "Migrated")
            val notebook = library.snapshot().notebooks.single()
            library.setWords(notebook.id, setOf("w1"))
            library.setSaved("w1", true)
            assertEquals(listOf(NotebookWord(notebook.id, "w1")), library.snapshot().memberships)
        } finally {
            database.close()
        }
    }

    @Test
    fun versionThreeAppliesAnEditedGoalAndCompletesTheOldQueueBeforeAnotherBook() = runBlocking {
        val day = LocalDate.ofEpochDay(100)
        createLegacyDatabase(3)
        val database = StudyDatabase.open(context, name)
        try {
            val study = StudyRepository(database, context.assets) { day }
            val resumed = study.dashboard(day)
            assertEquals(3, resumed.plan?.goal)
            assertEquals(1, resumed.newCompleted)
            assertEquals("w2", resumed.nextNewWord?.id)
            assertEquals(listOf("personal-one"), resumed.pendingPackIds)
            study.selectPacks(setOf("atlas-A1"))
            val answer = study.rate(day, StudyMode.New, "w2", Rating.Remembered)
            assertEquals("atlas-library", answer.dashboard.nextNewWord?.id)
            assertTrue(study.rate(day, StudyMode.New, "atlas-library", Rating.Unsure).offerBreak)
            assertEquals("w1", study.dashboard(day.plusDays(1)).nextDueWord?.id)
        } finally {
            database.close()
        }
    }

    @Test
    fun versionFourRemovesOnlyRetiredSourcesAndKeepsHistoricalAssociations() = runBlocking {
        val day = LocalDate.ofEpochDay(100)
        createLegacyDatabase(4)
        val database = StudyDatabase.open(context, name)
        try {
            val study = StudyRepository(database, context.assets) { day }
            val snapshot = study.ensurePlan(day)
            assertTrue(snapshot.selectedPackIds.isEmpty())
            assertTrue(snapshot.packs.isEmpty())
            assertEquals(null, snapshot.nextNewWord)
            assertEquals(null, database.studyDao().lastBook(100))
            assertEquals(1, snapshot.newCompleted)
            assertEquals("w1", study.dashboard(day.plusDays(1)).nextDueWord?.id)
            val sql = database.openHelper.readableDatabase
            sql.query("SELECT wordId,packId FROM daily_plan_sources").use {
                assertEquals(1, it.count)
                assertTrue(it.moveToFirst())
                assertEquals("w1", it.getString(0))
                assertEquals("foundations", it.getString(1))
            }
            study.selectPacks(setOf("atlas-A1"))
            assertEquals("atlas-library", study.ensurePlan(day).nextNewWord?.id)
        } finally {
            database.close()
        }
    }

    private fun createLegacyDatabase(version: Int) {
        val path = "${StudyDatabase::class.java.name}/$version.json"
        val schema = instrumentation.context.assets.open(path).bufferedReader().use {
            JSONObject(it.readText()).getJSONObject("database")
        }
        context.deleteDatabase(name)
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                fun create(sql: String) = db.execSQL(sql.replace("\${TABLE_NAME}", table))
                create(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) create(indices.getJSONObject(j).getString("createSql"))
            }
            val setup = schema.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
            db.execSQL("INSERT INTO study_words(id,spelling,partOfSpeech,definition,chineseDefinition,example,chineseExample) VALUES ('w1','one','n.','one','一','One.','一。'), ('w2','two','n.','two','二','Two.','二。')")
            db.execSQL("INSERT INTO study_packs(id,position,contentVersion) VALUES ('foundations',0,1)")
            db.execSQL("INSERT INTO study_pack_words VALUES ('foundations','w1',0), ('foundations','w2',1)")
            db.execSQL("INSERT INTO selected_study_packs VALUES ('foundations')")
            db.execSQL("INSERT INTO study_preferences VALUES (0,2)")
            db.execSQL("INSERT INTO daily_plans VALUES (100,2)")
            db.execSQL("INSERT INTO daily_plan_packs VALUES (100,'foundations',0)")
            db.execSQL("INSERT INTO daily_plan_words VALUES (100,'w1',0), (100,'w2',1)")
            db.execSQL("INSERT INTO learning_events VALUES (100,'New','w1','Forgot',1)")
            db.execSQL("INSERT INTO review_states VALUES ('w1',101,1,1)")
            if (version == 3) {
                db.execSQL("UPDATE study_preferences SET dailyLimit=3")
                db.execSQL("INSERT INTO study_packs VALUES ('personal-one',1,1,'Other')")
                db.execSQL("INSERT INTO study_pack_words VALUES ('personal-one','w2',0)")
                db.execSQL("INSERT INTO daily_plan_packs VALUES (100,'personal-one',1)")
            }
            if (version == 4) {
                db.execSQL("INSERT INTO daily_plan_sources VALUES (100,'w1','foundations',0), (100,'w2','foundations',0)")
                db.execSQL("INSERT INTO daily_plan_turns VALUES (100,'foundations')")
            }
            db.version = version
        }
    }
}
