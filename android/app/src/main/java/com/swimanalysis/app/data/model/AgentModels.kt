package com.swimanalysis.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AgentChatRequest(
    val message: String,
    @SerialName("conversation_id") val conversationId: String? = null
)

@Serializable
data class ChatEvent(
    val type: String = "",
    val text: String = "",
    val name: String = "",
    @SerialName("conversation_id") val conversationId: String? = null,
    val kind: String = "",
    val filename: String = "",
    val title: String = "",
    val url: String = ""
)

@Serializable
data class ChatAttachment(
    val kind: String = "",
    val filename: String = "",
    val title: String = "",
    val url: String = ""
)

@Serializable
data class VoiceSessionResponse(
    @SerialName("app_id") val appId: String = "",
    @SerialName("room_id") val roomId: String = "",
    @SerialName("task_id") val taskId: String = "",
    @SerialName("user_id") val userId: String = "",
    val token: String = "",
    @SerialName("bot_user_id") val botUserId: String = ""
)

@Serializable
data class VoiceStopRequest(
    @SerialName("task_id") val taskId: String,
    @SerialName("room_id") val roomId: String
)

@Serializable
data class ConversationDto(
    val id: String = "",
    val title: String = "",
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class ConversationListResponse(
    val items: List<ConversationDto> = emptyList()
)

@Serializable
data class ChatMessageDto(
    val role: String = "",
    val content: String = ""
)

@Serializable
data class MessageListResponse(
    val items: List<ChatMessageDto> = emptyList()
)

@Serializable
data class ScheduleDto(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    @SerialName("remind_at") val remindAt: String = "",
    val repeat: String = "none"
)

@Serializable
data class ScheduleListResponse(
    val items: List<ScheduleDto> = emptyList()
)

@Serializable
data class ScheduleCreateRequest(
    val title: String,
    val content: String = "",
    @SerialName("remind_at") val remindAt: String,
    val repeat: String = "none"
)

@Serializable
data class DocumentDto(
    val id: String = "",
    val title: String = "",
    @SerialName("chunk_count") val chunkCount: Int = 0,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class DocumentListResponse(
    val items: List<DocumentDto> = emptyList()
)

@Serializable
data class KbUploadRequest(
    val title: String,
    val content: String
)

@Serializable
data class KbUploadResponse(
    val status: String = "",
    val id: String = "",
    @SerialName("chunk_count") val chunkCount: Int = 0
)
@Serializable
data class NoteDto(
    val id: String = "",
    val title: String = "",
    val content: String = "",
    val date: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class NoteListResponse(
    val items: List<NoteDto> = emptyList()
)

@Serializable
data class NoteCreateRequest(
    val title: String,
    val content: String = "",
    val date: String = ""
)
@Serializable
data class ImageExtractResponse(
    val status: String = "",
    val text: String = ""
)
@Serializable
data class DocParseResponse(
    val status: String = "",
    val text: String = "",
    val filename: String = ""
)
@Serializable
data class UploadFileResponse(
    val status: String = "",
    @SerialName("file_id") val fileId: String = "",
    val filename: String = ""
)
@Serializable
data class DatabaseOverviewDto(
    val key: String = "",
    val name: String = "",
    val count: Int = 0,
    @SerialName("updated_at") val updatedAt: String? = null
)

@Serializable
data class DatabaseListResponse(
    val databases: List<DatabaseOverviewDto> = emptyList()
)

@Serializable
data class DatabaseItem(
    val id: String = "",
    val title: String = "",
    val highlight: String = "",
    val subtitle: String = "",
    val date: String = "",
    val badge: String = ""
)

@Serializable
data class DatabaseDetailResponse(
    val key: String = "",
    val name: String = "",
    val items: List<DatabaseItem> = emptyList()
)
@Serializable
data class SwimCompareSwimmer(
    val name: String = "",
    @SerialName("birth_date") val birthDate: String = "",
    @SerialName("current_age_months") val currentAgeMonths: Int? = null,
    @SerialName("current_age_label") val currentAgeLabel: String = "",
    val color: String = "#1a73e8"
)

@Serializable
data class SwimCompareRecord(
    val id: String = "",
    val swimmer: String = "",
    val event: String = "",
    val category: String = "训练",
    val competition: String = "",
    @SerialName("race_date") val raceDate: String = "",
    val result: String = "",
    @SerialName("result_seconds") val resultSeconds: Double? = null,
    @SerialName("age_months") val ageMonths: Int? = null,
    @SerialName("age_label") val ageLabel: String = "",
    val rank: String = "",
    val note: String = ""
)

@Serializable
data class SwimCompareResponse(
    val swimmers: List<SwimCompareSwimmer> = emptyList(),
    val events: List<String> = emptyList(),
    val records: List<SwimCompareRecord> = emptyList(),
    @SerialName("generated_at") val generatedAt: String = ""
)

@Serializable
data class SwimRecordCreateRequest(
    @SerialName("swimmer_name") val swimmerName: String,
    val event: String,
    val result: String,
    val category: String = "比赛",
    @SerialName("competition_name") val competitionName: String = "",
    @SerialName("race_date") val raceDate: String = "",
    val rank: String = "",
    val note: String = ""
)