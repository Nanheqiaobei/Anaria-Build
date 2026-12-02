package com.ai.assistance.operit.ui.features.chat.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ai.assistance.operit.data.model.ActivePrompt
import com.ai.assistance.operit.data.preferences.ActivePromptManager
import com.ai.assistance.operit.data.preferences.CharacterCardManager
import com.ai.assistance.operit.ui.features.chat.components.ChatHistorySelector
import com.ai.assistance.operit.ui.features.chat.viewmodel.ChatViewModel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun ChatHomeScreen(
        onOpenChat: () -> Unit,
        modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val actualViewModel: ChatViewModel = viewModel { ChatViewModel(context.applicationContext) }
    val chatHistories by actualViewModel.chatHistories.collectAsState()
    val currentChatId by actualViewModel.currentChatId.collectAsState()
    val searchQuery by actualViewModel.chatHistorySearchQuery.collectAsState()
    val activeStreamingChatIds by actualViewModel.activeStreamingChatIds.collectAsState()
    val historyDisplayMode by actualViewModel.historyDisplayMode.collectAsState()
    val autoSwitchCharacterCard by actualViewModel.autoSwitchCharacterCard.collectAsState()
    val autoSwitchChatOnCharacterSelect by
            actualViewModel.autoSwitchChatOnCharacterSelect.collectAsState()
    val activePromptManager = remember { ActivePromptManager.getInstance(context) }
    val activePrompt by
            activePromptManager.activePromptFlow.collectAsState(
                    initial = ActivePrompt.CharacterCard(CharacterCardManager.DEFAULT_CHARACTER_CARD_ID)
            )
    val coroutineScope = rememberCoroutineScope()

    ChatHistorySelector(
            modifier = modifier.fillMaxSize(),
            onNewChat = { characterCardName, characterGroupId ->
                val previousChatId = actualViewModel.currentChatId.value
                actualViewModel.createNewChat(characterCardName, characterGroupId)
                coroutineScope.launch {
                    val newChatId =
                            withTimeoutOrNull(1500) {
                                actualViewModel.currentChatId
                                        .filter { chatId ->
                                            !chatId.isNullOrBlank() && chatId != previousChatId
                                        }
                                        .first()
                            }
                    if (!newChatId.isNullOrBlank()) {
                        actualViewModel.showChatHistorySelector(false)
                        onOpenChat()
                    }
                }
            },
            onSelectChat = { chatId ->
                actualViewModel.switchChat(chatId)
                actualViewModel.showChatHistorySelector(false)
                onOpenChat()
            },
            onDeleteChat = { chatId -> actualViewModel.deleteChatHistory(chatId) },
            onUpdateChatTitle = { chatId, newTitle ->
                actualViewModel.updateChatTitle(chatId, newTitle)
            },
            onUpdateChatBinding = { chatId, characterCardName, characterGroupId ->
                actualViewModel.updateChatCharacterBinding(
                        chatId,
                        characterCardName,
                        characterGroupId
                )
            },
            onCreateGroup = { groupName, characterCardName, characterGroupId ->
                actualViewModel.createGroup(groupName, characterCardName, characterGroupId)
            },
            onUpdateChatOrderAndGroup = { reorderedHistories, movedItem, targetGroup ->
                actualViewModel.updateChatOrderAndGroup(
                        reorderedHistories,
                        movedItem,
                        targetGroup
                )
            },
            onUpdateGroupName = { oldName, newName, characterCardName ->
                actualViewModel.updateGroupName(oldName, newName, characterCardName)
            },
            onDeleteGroup = { groupName, deleteChats, characterCardName ->
                actualViewModel.deleteGroup(groupName, deleteChats, characterCardName)
            },
            chatHistories = chatHistories,
            currentId = currentChatId,
            activeStreamingChatIds = activeStreamingChatIds,
            searchQuery = searchQuery,
            onSearchQueryChange = actualViewModel::onChatHistorySearchQueryChange,
            historyDisplayMode = historyDisplayMode,
            onDisplayModeChange = actualViewModel::setHistoryDisplayMode,
            autoSwitchCharacterCard = autoSwitchCharacterCard,
            onAutoSwitchCharacterCardChange = actualViewModel::setAutoSwitchCharacterCard,
            autoSwitchChatOnCharacterSelect = autoSwitchChatOnCharacterSelect,
            onAutoSwitchChatOnCharacterSelectChange =
                    actualViewModel::setAutoSwitchChatOnCharacterSelect,
            activePrompt = activePrompt,
            homeMode = true
    )
}