package com.aiverse.feature.settings.presentation

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aiverse.core.util.truncateToUtf8Bytes
import com.aiverse.feature.agent.data.local.dao.RoleDao
import com.aiverse.feature.agent.data.local.entity.RoleEntity
import com.aiverse.feature.agent.domain.model.AvatarKind
import com.aiverse.feature.agent.domain.model.Role
import com.aiverse.feature.agent.domain.role.CharacterCardCodec
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject

/** 角色列表页状态：按 sortOrder 排好序的角色列表。 */
data class RolesUiState(
    val roles: List<Role> = emptyList(),
    val loading: Boolean = true
)

/**
 * 角色列表页状态：观察 Role 表（含停用角色），提供启停与删除。
 *
 * 读（observe）与写（DAO）都是 Room 线程池，统一放 IO 线程。内置角色不可删除，删除入口在调用方过滤，
 * 这里再做一次兜底过滤，避免批量回调拿到内置 id 时误删。
 */
@HiltViewModel
class RolesViewModel @Inject constructor(
    private val roleDao: RoleDao,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _state = MutableStateFlow(RolesUiState())
    val state: StateFlow<RolesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            roleDao.observeAll()
                .map { entities -> entities.map { it.toDomain() } }
                .collect { roles ->
                    _state.value = RolesUiState(roles = roles, loading = false)
                }
        }
    }

    /**
     * 导入一张酒馆角色卡（JSON，或内嵌卡片的 PNG），落成一个自定义角色。
     *
     * 卡片的性格 / 场景 / 开场白等字段在 [CharacterCardCodec] 里并入身份正文，这里只负责
     * 落头像文件、按 name 截断并算排序位。返回成功导入的条数（0 表示无法识别）。
     */
    suspend fun importCard(uri: Uri): Int = withContext(Dispatchers.IO) {
        val bytes = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext 0
        val card = runCatching { CharacterCardCodec.parse(bytes) }.getOrNull()
            ?: return@withContext 0

        val avatarPath = card.avatarPng?.let { png ->
            runCatching {
                val dir = File(context.filesDir, "roles").apply { mkdirs() }
                val file = File(dir, "card_${System.currentTimeMillis()}.png")
                file.outputStream().use { output -> output.write(png) }
                file.absolutePath
            }.getOrNull()
        }

        val now = System.currentTimeMillis()
        val maxOrder = roleDao.getAllOnce().maxOfOrNull { it.sortOrder } ?: 0
        val entity = RoleEntity(
            id = "role_" + UUID.randomUUID().toString().replace("-", "").take(16),
            name = card.name.trim().truncateToUtf8Bytes(Role.NAME_MAX_BYTES),
            description = card.description,
            identityPrompt = card.identityPrompt,
            tags = card.tags.distinct().joinToString(","),
            avatarKind = if (avatarPath != null) AvatarKind.IMAGE.name else AvatarKind.NONE.name,
            avatarValue = avatarPath.orEmpty(),
            enabled = true,
            isBuiltin = false,
            sortOrder = maxOrder + 1,
            createdAt = now,
            updatedAt = now,
            workspaceId = null
        )
        roleDao.upsert(entity)
        1
    }

    /** 切换单个角色的启用状态（内置默认角色也可停用，只是不可删除）。 */
    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                roleDao.setEnabledById(id, enabled, System.currentTimeMillis())
            }
        }
    }

    /** 批量启停。 */
    fun setEnabledBatch(ids: List<String>, enabled: Boolean) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                roleDao.setEnabled(ids, enabled, System.currentTimeMillis())
            }
        }
    }

    /** 删除单个角色（内置角色不可删，调用方已禁用入口，这里兜底过滤）。 */
    fun delete(role: Role) {
        if (role.isBuiltin) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { roleDao.deleteById(role.id) }
        }
    }

    /** 批量删除：只删非内置角色。 */
    fun deleteByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val deletable = roleDao.getAllOnce()
                    .filter { !it.isBuiltin && it.id in ids }
                    .map { it.id }
                if (deletable.isNotEmpty()) roleDao.deleteByIds(deletable)
            }
        }
    }
}
