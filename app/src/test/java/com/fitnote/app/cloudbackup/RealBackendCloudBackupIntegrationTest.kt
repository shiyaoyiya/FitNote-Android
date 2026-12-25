package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountHttpResponse
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.HttpAccountApi
import com.fitnote.app.account.SessionState
import com.fitnote.app.account.UrlConnectionAccountTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.ConnectException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Opt-in contract test for an isolated Spring Boot test deployment.
 * It is skipped in normal JVM runs; set FITNOTE_REAL_BACKEND_URL to run it.
 */
class RealBackendCloudBackupIntegrationTest {
    private val baseUrl: String
        get() = System.getenv("FITNOTE_REAL_BACKEND_URL").orEmpty().trim().trimEnd('/')

    @Test
    fun healthLoginEmptyUploadRetryAndServerPaginationUseTheRealBackend() = runBlocking {
        assumeTrue("未配置 FITNOTE_REAL_BACKEND_URL，跳过真实后端契约验证", baseUrl.startsWith("http"))

        val accountApi = HttpAccountApi()
        assertTrue(accountApi.check(baseUrl, 3_000) is ApiResult.Success)

        val suffix = System.currentTimeMillis().toString().takeLast(9)
        val username = "parity35_$suffix"
        val password = "Backup35pass"
        val registered = accountApi.register(baseUrl, username, password, password, "$username@example.com", 5_000)
        assertTrue("真实后端注册失败：$registered", registered is ApiResult.Success)
        val login = accountApi.login(baseUrl, username, password, 5_000)
        assertTrue("真实后端登录失败：$login", login is ApiResult.Success)
        val authenticated = SessionState.Authenticated((login as ApiResult.Success).value)

        val failFirstUpload = AtomicBoolean(true)
        val realApi = HttpCloudBackupApi(
            transport = FailFirstUploadTransport(UrlConnectionAccountTransport(), failFirstUpload)
        )
        val clock = AtomicLong(1_800_000_000_000L)
        var exports = 0
        val content = fullBackup("")
        val controller = CloudBackupController(
            api = realApi,
            exportBackup = {
                exports++
                if (exports == 1) content else fullBackup(",\"revision\":${exports - 1}")
            },
            clock = { clock.getAndIncrement() },
            pageSize = 2
        )
        assertTrue(controller.updateAccount(baseUrl, authenticated))
        controller.refresh()
        assertTrue(controller.state.value.list is CloudListState.Empty)

        controller.upload("第一次真实上传")
        val failed = controller.state.value.upload as CloudUploadState.Failure
        assertTrue(failed.canRetry)
        assertTrue(failed.message.contains("本地数据未改变"))
        assertEquals(1, exports)
        val afterFailure = realApi.list(
            baseUrl,
            authenticated.session.accessToken,
            page = 1,
            size = 2,
            keyword = "",
            timeoutMillis = 3_000
        ) as ApiResult.Success
        assertEquals(0, afterFailure.value.total)

        controller.retryUpload()
        val retryState = controller.state.value.upload
        assertTrue("真实后端重试上传失败：$retryState", retryState is CloudUploadState.Success)
        val first = retryState as CloudUploadState.Success
        assertEquals(1, exports)
        assertEquals(content.toByteArray(Charsets.UTF_8).size.toLong(), first.record.fileSize)
        assertEquals("1 个训练日 · 1 个模板 · 2 个动作 · 总容量 480 kg", first.record.summaryText())
        val afterRetry = controller.state.value.list as CloudListState.Content
        assertEquals(1, afterRetry.total)
        assertEquals(listOf(first.record.id), afterRetry.records.map { it.id })

        controller.upload("第二份")
        controller.upload("第三份")
        val firstPage = controller.state.value.list as CloudListState.Content
        assertEquals(1, firstPage.page)
        assertEquals(3, firstPage.total)
        assertEquals(2, firstPage.records.size)
        assertTrue(firstPage.hasNext)

        controller.nextPage()
        val secondPage = controller.state.value.list as CloudListState.Content
        assertEquals(2, secondPage.page)
        assertEquals(3, secondPage.total)
        assertEquals(1, secondPage.records.size)
        assertFalse(secondPage.hasNext)
        assertTrue(secondPage.hasPrevious)
        assertEquals(3, exports)

        val downloadProgress = mutableListOf<Int>()
        val downloaded = realApi.download(
            baseUrl,
            authenticated.session.accessToken,
            first.record.id!!,
            3_000
        ) { downloadProgress += it }
        assertTrue("真实后端下载失败：$downloaded", downloaded is ApiResult.Success)
        assertEquals(content, (downloaded as ApiResult.Success).value)
        assertEquals(0, downloadProgress.first())
        assertEquals(100, downloadProgress.last())

        val deleted = realApi.delete(
            baseUrl,
            authenticated.session.accessToken,
            first.record.id,
            3_000
        )
        assertTrue("真实后端删除失败：$deleted", deleted is ApiResult.Success)
        val afterDelete = realApi.list(
            baseUrl,
            authenticated.session.accessToken,
            page = 1,
            size = 2,
            keyword = "",
            timeoutMillis = 3_000
        ) as ApiResult.Success
        assertEquals(2, afterDelete.value.total)
        assertFalse(afterDelete.value.records.any { it.id == first.record.id })
        val deletedDownload = realApi.download(
            baseUrl,
            authenticated.session.accessToken,
            first.record.id,
            3_000
        ) as ApiResult.Failure
        assertEquals(404, deletedDownload.httpStatus)
        assertTrue(deletedDownload.message.contains("不存在"))

        val denied = realApi.list(
            baseUrl,
            "invalid-cloud-backup-token",
            page = 1,
            size = 2,
            keyword = "",
            timeoutMillis = 3_000
        ) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
    }

    private fun fullBackup(extraRootField: String): String =
        """{"version":"1.0","backupType":"full","backupTime":"2026-12-15T06:30:00Z"$extraRootField,"data":{"fitness_actions":[{"id":"a1","name":"卧推"},{"id":"a2","name":"划船"}],"fitness_templates":[{"id":"t1","name":"胸背"}],"fitness_daydata":{"2026-12-15":{"templates":{"胸背":{"actionOrder":["卧推"],"actionSets":{"卧推":1}}},"entries":{"卧推":[{"input":"8x60","isPlaceholder":false,"stages":[{"weight":60,"reps":8}]}]}}},"fitness_annivs":[]}}"""

    private class FailFirstUploadTransport(
        private val delegate: AccountTransport,
        private val failFirstUpload: AtomicBoolean
    ) : AccountTransport {
        override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse {
            if (request.url.endsWith("/api/backup/upload") &&
                failFirstUpload.compareAndSet(true, false)
            ) {
                throw ConnectException("受控断网：首次上传未发送到服务器")
            }
            return delegate.execute(request)
        }
    }
}
