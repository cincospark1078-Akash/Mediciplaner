package com.mediciplanner.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.dao.PatientDao
import com.mediciplanner.app.data.local.entity.PatientEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PatientDaoTest {

    private lateinit var database: MediciDatabase
    private lateinit var patientDao: PatientDao

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        patientDao = database.patientDao()
    }

    @After
    fun closeDb() {
        database.close()
    }

    @Test
    fun insertPatientAndReadBackById_matchesNameAndRelation() = runTest {
        val patient = PatientEntity(
            name = "রহিমা বেগম",
            relation = "দাদি",
            photoPath = null,
            createdAt = 1700000000000L
        )

        val insertedId = patientDao.insertPatient(patient)
        assertTrue(insertedId > 0L)

        val loaded = patientDao.getPatientById(insertedId).first()
        assertNotNull(loaded)
        assertEquals("রহিমা বেগম", loaded?.name)
        assertEquals("দাদি", loaded?.relation)
    }

    @Test
    fun migration11To12_createsPatientsTableWithoutTouchingExistingTables() {
        val v11Db = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(
                ApplicationProvider.getApplicationContext()
            )
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS prescriptions (id TEXT PRIMARY KEY NOT NULL, doctorName TEXT)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                })
                .build()
        ).writableDatabase

        v11Db.execSQL("INSERT INTO prescriptions (id, doctorName) VALUES ('p1', 'Dr. Rahman')")

        MediciDatabase.MIGRATION_11_12.migrate(v11Db)

        v11Db.query("SELECT doctorName FROM prescriptions WHERE id = 'p1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Dr. Rahman", cursor.getString(0))
        }

        v11Db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'patients'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("patients", cursor.getString(0))
        }
        v11Db.close()
    }
}
