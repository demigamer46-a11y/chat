package com.example

import com.example.data.model.SchoolClass
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Test

class SchoolClassOrderTest {
  @Test
  fun classesSortAllClassesFirstThenCreationOrderOneToTen() {
    val shuffled =
      listOf(
        SchoolClass(id = "c10", name = "Class 10", createdAt = Timestamp(1010, 0)),
        SchoolClass(id = "c2", name = "Class 2", createdAt = Timestamp(1002, 0)),
        SchoolClass(id = SchoolClass.ALL_CLASSES_ID, name = "Circular", createdAt = Timestamp(999, 0)),
        SchoolClass(id = "c1", name = "Class 1", createdAt = Timestamp(1001, 0)),
        SchoolClass(id = "c9", name = "Class 9", createdAt = Timestamp(1009, 0)),
        SchoolClass(id = "c3", name = "Class 3", createdAt = Timestamp(1003, 0)),
        SchoolClass(id = "c_custom", name = "A-Section Alpha", createdAt = Timestamp(1011, 0)),
      )

    val sortedNames = shuffled.sortedWith(SchoolClass.CREATION_PRIORITY_COMPARATOR).map { it.name }

    assertEquals(
      listOf(
        "Circular",
        "Class 1",
        "Class 2",
        "Class 3",
        "Class 9",
        "Class 10",
        "A-Section Alpha",
      ),
      sortedNames,
    )
  }

  @Test
  fun tiedCreationTimestampsFallBackToNaturalNumericOrderOneToTen() {
    val batchTime = Timestamp(1000, 0)
    val classes =
      (10 downTo 1).map { num ->
        SchoolClass(id = "class_$num", name = "Class $num", createdAt = batchTime)
      }

    val sortedNames = classes.sortedWith(SchoolClass.CREATION_PRIORITY_COMPARATOR).map { it.name }

    assertEquals((1..10).map { "Class $it" }, sortedNames)
  }

  @Test
  fun explicitSortOrderAlwaysWinsOverAlphabeticalAndCreatedAt() {
    val classes =
      listOf(
        SchoolClass(id = "c4", name = "Fourth Class", sortOrder = 4L, createdAt = Timestamp(1001, 0)),
        SchoolClass(id = "c2", name = "Second Class", sortOrder = 2L, createdAt = Timestamp(1004, 0)),
        SchoolClass(id = SchoolClass.ALL_CLASSES_ID, name = "Circular", sortOrder = 0L, createdAt = Timestamp(1010, 0)),
        SchoolClass(id = "c3", name = "Third Class", sortOrder = 3L, createdAt = Timestamp(1002, 0)),
        SchoolClass(id = "c1", name = "First Class", sortOrder = 1L, createdAt = Timestamp(1005, 0)),
      )

    val sortedNames = classes.sortedWith(SchoolClass.CREATION_PRIORITY_COMPARATOR).map { it.name }

    assertEquals(
      listOf("Circular", "First Class", "Second Class", "Third Class", "Fourth Class"),
      sortedNames,
    )
  }

  @Test
  fun normalizeDisplayReplacesLegacyAllClassesSchoolWideWithCircular() {
    val legacy =
      SchoolClass(
        id = SchoolClass.ALL_CLASSES_ID,
        name = "All Classes",
        section = "School-wide",
      )
    val normalized = legacy.normalizeDisplay()
    assertEquals("Circular", normalized.name)
    assertEquals("", normalized.section)
  }
}
