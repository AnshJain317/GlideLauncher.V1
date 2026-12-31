package com.example.pixelclonelauncher.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkspaceItemDao {
    @Query("SELECT * FROM workspace_items")
    fun getAllItems(): Flow<List<WorkspaceItemEntity>>

    @Query("SELECT * FROM workspace_items")
    suspend fun getAllItemsOnce(): List<WorkspaceItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: WorkspaceItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<WorkspaceItemEntity>)

    @Update
    suspend fun updateItem(item: WorkspaceItemEntity)

    @Update
    suspend fun updateItems(items: List<WorkspaceItemEntity>)

    @Delete
    suspend fun deleteItem(item: WorkspaceItemEntity)

    @Query("DELETE FROM workspace_items WHERE id = :id")
    suspend fun deleteById(id: Int)

    @Query("DELETE FROM workspace_items WHERE folderId = :folderId")
    suspend fun deleteByFolderId(folderId: String)

    @Query("DELETE FROM workspace_items WHERE packageName = :packageName AND type != 'WIDGET'")
    suspend fun deleteAppItemsByPackageName(packageName: String)

    @Query("DELETE FROM workspace_items")
    suspend fun clearAllItems()

    @Query("SELECT COUNT(*) FROM workspace_items")
    suspend fun getItemCount(): Int

    /**
     * Atomically replaces every workspace, dock, folder, and widget row inside one transaction.
     * Folder child rows are remapped via [parentFolderKey] so restored folders preserve their children.
     */
    @Transaction
    suspend fun replaceAllFromBackup(
        topLevelItems: List<WorkspaceItemEntity>,
        folderTempKeyByIndex: Map<Int, String>,
        childrenByFolderTempKey: Map<String, List<WorkspaceItemEntity>>
    ) {
        clearAllItems()
        topLevelItems.forEachIndexed { idx, item ->
            val insertedId = insertItem(item)
            val tempKey = folderTempKeyByIndex[idx]
            if (tempKey != null) {
                val children = childrenByFolderTempKey[tempKey].orEmpty()
                if (children.isNotEmpty()) {
                    val mapped = children.mapIndexed { childIdx, child ->
                        child.copy(
                            id = 0,
                            folderId = insertedId.toString(),
                            pageIndex = item.pageIndex,
                            cellX = childIdx,
                            cellY = 0,
                            container = item.container
                        )
                    }
                    insertItems(mapped)
                }
            }
        }
    }
}