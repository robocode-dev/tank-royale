package dev.robocode.tankroyale.server.connection

import org.slf4j.LoggerFactory
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

/**
 * Runs tasks on the threads of an [executor], those with the same key one at a time in the order they were submitted.
 * Tasks with different keys still run at the same time. A key is only kept while it has tasks.
 */
internal class OrderedTasks<K : Any>(private val executor: Executor) {

    private val log = LoggerFactory.getLogger(this::class.java)

    /** The waiting tasks of each key a thread is busy with. */
    private val waiting = HashMap<K, ArrayDeque<() -> Unit>>()

    /** @throws RejectedExecutionException when the executor has been shut down. */
    fun submit(key: K, task: () -> Unit) {
        synchronized(waiting) {
            val tasks = waiting[key]
            if (tasks != null) {
                tasks += task
                return
            }
            waiting[key] = ArrayDeque(listOf(task))
        }
        try {
            executor.execute { runAll(key) }
        } catch (exception: RejectedExecutionException) {
            synchronized(waiting) { waiting.remove(key) }
            throw exception
        }
    }

    private fun runAll(key: K) {
        while (true) {
            val task = synchronized(waiting) {
                waiting.getValue(key).removeFirstOrNull() ?: run {
                    waiting.remove(key)
                    return
                }
            }
            try {
                task()
            } catch (exception: Exception) {
                log.error("Task failed", exception)
            }
        }
    }
}
