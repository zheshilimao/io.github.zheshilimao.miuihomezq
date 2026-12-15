package io.github.zheshilimao.miuihomezq.feats.hook

import java.lang.reflect.Field
import java.lang.reflect.Method

/** 桌面内部类/方法都靠反射访问，统一包一层，避免每个 hook 重复写 runCatching。 */
internal object Reflect {
    fun loadClass(loader: ClassLoader, name: String): Class<*>? =
        runCatching { Class.forName(name, false, loader) }.getOrNull()

    fun findMethod(
        clazz: Class<*>?,
        name: String,
        vararg parameterTypes: Class<*>,
    ): Method? {
        var current: Class<*>? = clazz
        while (current != null) {
            val type = current
            val method = runCatching {
                type.getDeclaredMethod(name, *parameterTypes)
            }.getOrNull()
            if (method != null) {
                runCatching { method.isAccessible = true }
                return method
            }
            current = type.superclass
        }
        return null
    }

    fun findMethods(clazz: Class<*>?, name: String): List<Method> {
        if (clazz == null) return emptyList()
        val result = mutableListOf<Method>()
        var current: Class<*>? = clazz
        while (current != null) {
            val type = current
            // 只收集 MIUI 自己声明的实现，避免把 View / RecyclerView.Adapter
            // 等框架基类的同名方法也一起 hook。
            if (type.name.startsWith("com.miui.")) {
                runCatching {
                    type.declaredMethods.filter { it.name == name }.forEach { method ->
                        runCatching { method.isAccessible = true }
                        result += method
                    }
                }
            }
            current = type.superclass
        }
        return result
    }

    fun findMethodByArity(clazz: Class<*>?, name: String, arity: Int): Method? {
        var current: Class<*>? = clazz
        while (current != null) {
            val type = current
            val method = runCatching {
                type.declaredMethods.firstOrNull {
                    it.name == name && it.parameterCount == arity
                }
            }.getOrNull()
            if (method != null) {
                runCatching { method.isAccessible = true }
                return method
            }
            current = type.superclass
        }
        return null
    }

    fun findField(clazz: Class<*>?, name: String): Field? {
        var current: Class<*>? = clazz
        while (current != null) {
            val type = current
            val field = runCatching { type.getDeclaredField(name) }.getOrNull()
            if (field != null) {
                runCatching { field.isAccessible = true }
                return field
            }
            current = type.superclass
        }
        return null
    }

    fun fieldValue(target: Any?, name: String): Any? {
        if (target == null) return null
        val field = findField(target.javaClass, name) ?: return null
        return runCatching { field.get(target) }.getOrNull()
    }

    fun staticFieldValue(clazz: Class<*>?, name: String): Any? {
        val field = findField(clazz, name) ?: return null
        return runCatching { field.get(null) }.getOrNull()
    }

    fun setStaticBoolean(clazz: Class<*>?, name: String, value: Boolean): Boolean {
        val field = findField(clazz, name) ?: return false
        return runCatching {
            field.setBoolean(null, value)
            true
        }.getOrDefault(false)
    }

    fun invoke(target: Any?, method: Method?, vararg args: Any?): Any? {
        if (method == null) return null
        return runCatching { method.invoke(target, *args) }.getOrNull()
    }

    fun invokeByName(target: Any?, name: String, vararg args: Any?): Any? {
        if (target == null) return null
        val method = findMethodByArity(target.javaClass, name, args.size) ?: return null
        return invoke(target, method, *args)
    }
}
