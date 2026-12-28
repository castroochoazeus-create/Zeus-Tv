package com.zeus.tv.data

import androidx.room.*
import com.zeus.tv.models.Category
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Category entity.
 */
@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories WHERE profileId = :profileId ORDER BY `order` ASC")
    fun getCategoriesByProfile(profileId: Long): Flow<List<Category>>

    @Query("SELECT * FROM categories WHERE categoryId = :categoryId")
    suspend fun getCategoryById(categoryId: Long): Category?

    @Query("SELECT * FROM categories WHERE profileId = :profileId")
    suspend fun getCategoriesSnapshot(profileId: Long): List<Category>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: Category)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategories(categories: List<Category>)

    @Update
    suspend fun updateCategory(category: Category)

    @Delete
    suspend fun deleteCategory(category: Category)

    @Query("DELETE FROM categories WHERE profileId = :profileId")
    suspend fun deleteCategoriesByProfile(profileId: Long)

    @Query("DELETE FROM categories")
    suspend fun deleteAllCategories()
}