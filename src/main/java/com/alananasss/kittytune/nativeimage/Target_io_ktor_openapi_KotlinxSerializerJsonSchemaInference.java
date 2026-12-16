package com.alananasss.kittytune.nativeimage;

import com.oracle.svm.core.annotate.Substitute;
import com.oracle.svm.core.annotate.TargetClass;
import io.ktor.openapi.JsonSchema;
import kotlin.jvm.functions.Function1;
import kotlin.jvm.internal.DefaultConstructorMarker;
import kotlin.reflect.KType;
import kotlinx.serialization.modules.SerializersModule;

/**
 * Strips Ktor's OpenAPI schema inference engine (300+ io.ktor.openapi.* classes) that
 * KotlinxSerializationConverter constructs unconditionally on HTTP client setup.
 */
@TargetClass(className = "io.ktor.openapi.KotlinxSerializerJsonSchemaInference")
final class Target_io_ktor_openapi_KotlinxSerializerJsonSchemaInference {

    @Substitute
    public Target_io_ktor_openapi_KotlinxSerializerJsonSchemaInference(
        SerializersModule module,
        Function1<?, ?> formats
    ) {
    }

    @Substitute
    public Target_io_ktor_openapi_KotlinxSerializerJsonSchemaInference(
        SerializersModule module,
        Function1<?, ?> formats,
        int mask,
        DefaultConstructorMarker marker
    ) {
    }

    @Substitute
    public JsonSchema buildSchema(KType type) {
        throw new UnsupportedOperationException("OpenAPI schema inference is disabled in native builds");
    }
}
