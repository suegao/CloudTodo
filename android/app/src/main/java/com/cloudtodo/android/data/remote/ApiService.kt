package com.cloudtodo.android.data.remote

import com.cloudtodo.android.data.remote.dto.AttachmentDto
import com.cloudtodo.android.data.remote.dto.AuthRequest
import com.cloudtodo.android.data.remote.dto.AuthResponse
import com.cloudtodo.android.data.remote.dto.BatchTaskRequest
import com.cloudtodo.android.data.remote.dto.CryptoKeyDto
import com.cloudtodo.android.data.remote.dto.EncryptedAuthRequest
import com.cloudtodo.android.data.remote.dto.FocusSessionDto
import com.cloudtodo.android.data.remote.dto.FocusSessionRequest
import com.cloudtodo.android.data.remote.dto.FolderDto
import com.cloudtodo.android.data.remote.dto.HabitCheckinDto
import com.cloudtodo.android.data.remote.dto.HabitCheckinRequest
import com.cloudtodo.android.data.remote.dto.HabitDto
import com.cloudtodo.android.data.remote.dto.HabitRequest
import com.cloudtodo.android.data.remote.dto.HabitUpdateRequest
import com.cloudtodo.android.data.remote.dto.ListDto
import com.cloudtodo.android.data.remote.dto.SmartParseDto
import com.cloudtodo.android.data.remote.dto.SmartParseRequest
import com.cloudtodo.android.data.remote.dto.StepDto
import com.cloudtodo.android.data.remote.dto.StorageInfoDto
import com.cloudtodo.android.data.remote.dto.SyncChangesDto
import com.cloudtodo.android.data.remote.dto.SyncPushDto
import com.cloudtodo.android.data.remote.dto.TagDto
import com.cloudtodo.android.data.remote.dto.SyncPushResultDto
import com.cloudtodo.android.data.remote.dto.TaskDto
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming

/**
 * 后端 REST 接口（路径相对 baseUrl，均不带前导斜杠）。
 */
interface ApiService {

    /* ---------------- 认证 ---------------- */

    @GET("api/auth/crypto-key")
    suspend fun getCryptoKey(): CryptoKeyDto

    @POST("api/auth/register")
    suspend fun register(@Body req: EncryptedAuthRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body req: EncryptedAuthRequest): AuthResponse

    /** 仅服务端 crypto-key 返回 404（未启用加密）时回退使用。 */
    @POST("api/auth/login")
    suspend fun loginPlain(@Body req: AuthRequest): AuthResponse

    /** 仅服务端 crypto-key 返回 404（未启用加密）时回退使用。 */
    @POST("api/auth/register")
    suspend fun registerPlain(@Body req: AuthRequest): AuthResponse

    /* ---------------- 系统 ---------------- */

    @GET("api/system/storage-info")
    suspend fun storageInfo(): StorageInfoDto

    /* ---------------- 多端同步 ---------------- */

    @GET("api/sync/changes")
    suspend fun pullChanges(@Query("since") since: String?): SyncChangesDto

    @POST("api/sync/push")
    suspend fun pushChanges(@Body body: SyncPushDto): SyncPushResultDto

    /* ---------------- 清单 / 分组 ---------------- */

    @GET("api/lists")
    suspend fun lists(): List<ListDto>

    @POST("api/lists")
    suspend fun createList(@Body list: ListDto): ListDto

    @PUT("api/lists/{id}")
    suspend fun updateList(@Path("id") id: String, @Body list: ListDto): ListDto

    @DELETE("api/lists/{id}")
    suspend fun deleteList(@Path("id") id: String): Response<Unit>

    /* ---------------- 标签 ---------------- */

    @GET("api/tags")
    suspend fun tags(): List<TagDto>

    @POST("api/tags")
    suspend fun createTag(@Body tag: TagDto): TagDto

    @PUT("api/tags/{id}")
    suspend fun updateTag(@Path("id") id: String, @Body tag: TagDto): TagDto

    @DELETE("api/tags/{id}")
    suspend fun deleteTag(@Path("id") id: String): Response<Unit>

    @GET("api/folders")
    suspend fun folders(): List<FolderDto>

    @POST("api/folders")
    suspend fun createFolder(@Body folder: FolderDto): FolderDto

    @PUT("api/folders/{id}")
    suspend fun updateFolder(@Path("id") id: String, @Body folder: FolderDto): FolderDto

    @DELETE("api/folders/{id}")
    suspend fun deleteFolder(@Path("id") id: String): Response<Unit>

    /* ---------------- 任务 ---------------- */

    @GET("api/tasks/suggestions")
    suspend fun suggestions(): List<TaskDto>

    @POST("api/tasks/parse-smart")
    suspend fun parseSmart(@Body req: SmartParseRequest): SmartParseDto

    @POST("api/tasks/batch")
    suspend fun batchTasks(@Body body: BatchTaskRequest): Response<Unit>

    @POST("api/tasks")
    suspend fun createTask(@Body task: TaskDto): TaskDto

    @GET("api/tasks/{id}")
    suspend fun getTask(@Path("id") id: String): TaskDto

    @PUT("api/tasks/{id}")
    suspend fun updateTask(@Path("id") id: String, @Body task: TaskDto): TaskDto

    @DELETE("api/tasks/{id}")
    suspend fun deleteTask(@Path("id") id: String): Response<Unit>

    @POST("api/tasks/{id}/complete")
    suspend fun completeTask(@Path("id") id: String): TaskDto

    @POST("api/tasks/{id}/reopen")
    suspend fun reopenTask(@Path("id") id: String): TaskDto

    @POST("api/tasks/{id}/restore")
    suspend fun restoreTask(@Path("id") id: String): TaskDto

    @DELETE("api/tasks/{id}/permanent")
    suspend fun purgeTask(@Path("id") id: String): Response<Unit>

    @POST("api/tasks/{id}/my-day")
    suspend fun addToMyDay(@Path("id") id: String, @Query("date") date: String): TaskDto

    @DELETE("api/tasks/{id}/my-day")
    suspend fun removeFromMyDay(@Path("id") id: String): TaskDto

    @DELETE("api/tasks/completed")
    suspend fun clearCompleted(): Response<Unit>

    /* ---------------- 步骤 ---------------- */

    @GET("api/tasks/{taskId}/steps")
    suspend fun steps(@Path("taskId") taskId: String): List<StepDto>

    @POST("api/tasks/{taskId}/steps")
    suspend fun createStep(@Path("taskId") taskId: String, @Body step: StepDto): StepDto

    @PUT("api/steps/{id}")
    suspend fun updateStep(@Path("id") id: String, @Body step: StepDto): StepDto

    @DELETE("api/steps/{id}")
    suspend fun deleteStep(@Path("id") id: String): Response<Unit>

    /* ---------------- 习惯 / 打卡 ---------------- */

    @GET("api/habits")
    suspend fun habits(@Query("includeArchived") includeArchived: Boolean = false): List<HabitDto>

    @POST("api/habits")
    suspend fun createHabit(@Body body: HabitRequest): HabitDto

    @PUT("api/habits/{id}")
    suspend fun updateHabit(@Path("id") id: String, @Body body: HabitUpdateRequest): HabitDto

    @GET("api/habits/{id}/checkins")
    suspend fun habitCheckins(@Path("id") id: String): List<HabitCheckinDto>

    @PUT("api/habits/{id}/checkins/{date}")
    suspend fun setHabitCheckin(
        @Path("id") id: String,
        @Path("date") date: String,
        @Body body: HabitCheckinRequest,
    ): HabitCheckinDto

    /* ---------------- 专注记录 ---------------- */

    @GET("api/focus/sessions")
    suspend fun focusSessions(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("taskId") taskId: String? = null,
    ): List<FocusSessionDto>

    @POST("api/focus/sessions")
    suspend fun createFocusSession(@Body body: FocusSessionRequest): FocusSessionDto

    /* ---------------- 附件 ---------------- */

    @Multipart
    @POST("api/tasks/{taskId}/attachments")
    suspend fun uploadAttachment(
        @Path("taskId") taskId: String,
        @Part file: MultipartBody.Part,
    ): AttachmentDto

    @GET("api/tasks/{taskId}/attachments")
    suspend fun attachments(@Path("taskId") taskId: String): List<AttachmentDto>

    @DELETE("api/attachments/{id}")
    suspend fun deleteAttachment(@Path("id") id: String): Response<Unit>

    /** 流式下载（LOCAL 模式走后端代理；MinIO 模式可直接用 downloadUrl） */
    @Streaming
    @GET("api/attachments/{id}/download")
    suspend fun downloadAttachment(@Path("id") id: String): ResponseBody
}
