package com.oriontube.app.data.comments

import android.text.Html
import com.oriontube.app.data.bestImageUrl
import com.oriontube.app.data.stream.NewPipeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.stream.Description

data class ReadOnlyComment(val id: String, val author: String, val avatar: String?, val text: String, val date: String, val likes: String)
data class CommentsPage(val comments: List<ReadOnlyComment>, val next: Page?, val disabled: Boolean = false)

private fun CommentsInfoItem.toComment(): ReadOnlyComment {
    val description = commentText
    val content = description.content()
    val text = if (description.type() == Description.Type.HTML) Html.fromHtml(content, Html.FROM_HTML_MODE_LEGACY).toString() else content
    return ReadOnlyComment(commentId.orEmpty(), uploaderName.orEmpty(), uploaderAvatars.bestImageUrl(),
        text, textualUploadDate.orEmpty(), textualLikeCount.orEmpty())
}

object CommentsSource {
    suspend fun first(url: String): CommentsPage = withContext(Dispatchers.IO) {
        NewPipeSource.updateLocalization()
        val info = CommentsInfo.getInfo(url) ?: return@withContext CommentsPage(emptyList(), null, true)
        CommentsPage(info.relatedItems.map { it.toComment() }, info.nextPage, info.isCommentsDisabled)
    }
    suspend fun more(url: String, page: Page): CommentsPage = withContext(Dispatchers.IO) {
        NewPipeSource.updateLocalization()
        val result = CommentsInfo.getMoreItems(org.schabi.newpipe.extractor.NewPipe.getServiceByUrl(url), url, page)
        CommentsPage(result.items.map { it.toComment() }, result.nextPage)
    }
}
