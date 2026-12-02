package com.papsign.ktor.openapigen

import kotlin.reflect.*
import kotlin.reflect.full.createType
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.withNullability
import kotlin.reflect.jvm.jvmErasure

val unitKType = getKType<Unit>()

internal inline fun <reified T> isNullable(): Boolean {
    return null is T
}

@PublishedApi
internal inline fun <reified T> getKType() = typeOf<T>()

internal fun KType.strip(nullable: Boolean = isMarkedNullable): KType {
    return jvmErasure.createType(arguments, nullable)
}

internal fun KType.deepStrip(nullable: Boolean = isMarkedNullable): KType {
    return jvmErasure.createType(arguments.map { it.copy(type = it.type?.deepStrip()) }, nullable)
}

data class KTypeProperty(
    val name: String,
    val type: KType,
    val source: KProperty1<*, *>
)

internal fun KType.specializeFor(ownerType: KType): KType {
    val substitutions = ownerType.jvmErasure.typeParameters
        .zip(ownerType.arguments)
        .mapNotNull { (parameter, projection) -> projection.type?.let { parameter to it } }
        .toMap()

    fun specialize(type: KType): KType {
        val typeParameter = type.classifier as? KTypeParameter
        if (typeParameter != null) {
            return substitutions[typeParameter]
                ?.withNullability(substitutions.getValue(typeParameter).isMarkedNullable || type.isMarkedNullable)
                ?: type
        }

        val klass = type.classifier as? KClass<*> ?: return type
        return klass.createType(
            type.arguments.map { projection ->
                projection.type?.let { projection.copy(type = specialize(it)) } ?: projection
            },
            type.isMarkedNullable,
            type.annotations
        )
    }

    return specialize(this)
}

val KType.memberProperties: List<KTypeProperty>
    get() {
        return jvmErasure.memberProperties.map {
            KTypeProperty(it.name, it.returnType.specializeFor(this), it)
        }
    }

internal val KClass<*>.isInterface get() = java.isInterface
