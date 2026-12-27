package icu.nullptr.hidemyapplist.common

object CollectionUtils {
    inline fun <K, V> MutableMap<K, V>.removeIfWithCount(predicate: (K, V) -> Boolean): Int {
        val iterator = this.iterator()
        var count = 0
        while (iterator.hasNext()) {
            val element = iterator.next()
            if (predicate(element.key, element.value)) {
                iterator.remove()
                count++
            }
        }

        return count
    }

    inline fun <K> MutableCollection<K>.removeIfWithCount(predicate: (K) -> Boolean): Int {
        val iterator = this.iterator()
        var count = 0
        while (iterator.hasNext()) {
            val element = iterator.next()
            if (predicate(element)) {
                iterator.remove()
                count++
            }
        }

        return count
    }

    fun <T> MutableCollection<T>.sync(elements: Array<T>) {
        clear()
        addAll(elements)
    }

    fun <T> MutableCollection<T>.sync(elements: Iterable<T>) {
        if (elements === this) return
        clear()
        addAll(elements)
    }

    fun <K, V> MutableMap<K, V>.sync(from: Map<K, V>) {
        if (from === this) return
        clear()
        putAll(from)
    }

    fun <T> Collection<T>?.contains(value: T) = this?.contains(value) ?: false
}
