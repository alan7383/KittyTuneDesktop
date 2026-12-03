#include <jni.h>

#ifdef _WIN32
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#elif !defined(__APPLE__)
#include <dlfcn.h>
#endif

#include <algorithm>
#include <cstdint>
#include <cstring>
#include <fstream>
#include <memory>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

#define STB_IMAGE_IMPLEMENTATION
#define STBI_ONLY_PNG
#define STBI_ONLY_JPEG
#define STBI_ONLY_BMP
#define STBI_ONLY_GIF
#include "stb_image.h"

#ifdef __APPLE__
#include "KittyTuneRiveBackend.hpp"
#include "rive/renderer/texture.hpp"
#include "rive/renderer/render_context.hpp"
#include "rive/renderer/render_target.hpp"
#else
#include "glad_custom.h"
#include "rive/renderer/texture.hpp"
#include "rive/renderer/gl/render_context_gl_impl.hpp"
#include "rive/renderer/gl/render_target_gl.hpp"
#endif

#include "rive/artboard.hpp"
#include "rive/assets/image_asset.hpp"
#include "rive/animation/state_machine_instance.hpp"
#include "rive/event.hpp"
#include "rive/event_report.hpp"
#include "rive/factory.hpp"
#include "rive/file.hpp"
#include "rive/file_asset_loader.hpp"
#include "rive/hit_result.hpp"
#include "rive/text/font_hb.hpp"
#include "rive/text/text_value_run.hpp"
#include "rive/text_engine.hpp"
#include "rive/viewmodel/viewmodel_instance.hpp"
#include "rive/viewmodel/viewmodel_instance_boolean.hpp"
#include "rive/viewmodel/viewmodel_instance_string.hpp"
#include "rive/viewmodel/viewmodel_instance_trigger.hpp"
#include "rive/viewmodel/viewmodel_instance_viewmodel.hpp"
#include "rive/renderer/rive_renderer.hpp"

using namespace rive;
using namespace rive::gpu;

#ifndef __APPLE__
#ifndef GL_PRIMITIVE_RESTART_FIXED_INDEX
#define GL_PRIMITIVE_RESTART_FIXED_INDEX 0x8D69
#endif
#ifndef GL_LAST_VERTEX_CONVENTION_ANGLE
#define GL_LAST_VERTEX_CONVENTION_ANGLE 0x8E4E
#endif
#endif

namespace {

#ifndef __APPLE__
void* resolveGlProc(const char* name) {
    if (!name) return nullptr;

#ifdef _WIN32
    using PFN_eglGetProcAddress = void* (__stdcall*)(const char*);
    using PFN_wglGetProcAddress = void* (__stdcall*)(const char*);

    // Nucleus Tao under Windows uses ANGLE (libGLESv2.dll + libEGL.dll).
    HMODULE glesMod = GetModuleHandleA("libGLESv2.dll");
    if (!glesMod) glesMod = GetModuleHandleA("libGLESv2");
    if (glesMod) {
        if (void* p = reinterpret_cast<void*>(GetProcAddress(glesMod, name))) {
            return p;
        }
        HMODULE eglMod = GetModuleHandleA("libEGL.dll");
        if (!eglMod) eglMod = GetModuleHandleA("libEGL");
        if (eglMod) {
            auto eglGetProc = reinterpret_cast<PFN_eglGetProcAddress>(
                GetProcAddress(eglMod, "eglGetProcAddress"));
            if (eglGetProc) {
                if (void* p = eglGetProc(name)) return p;
            }
        }
        return nullptr;
    }

    // Fallback for standalone Desktop WGL test contexts if libGLESv2 isn't loaded.
    HMODULE glMod = GetModuleHandleA("opengl32.dll");
    if (glMod) {
        auto wglGetProc = reinterpret_cast<PFN_wglGetProcAddress>(
            GetProcAddress(glMod, "wglGetProcAddress"));
        if (wglGetProc) {
            void* p = wglGetProc(name);
            if (p && p != reinterpret_cast<void*>(0x1) && p != reinterpret_cast<void*>(0x2) &&
                p != reinterpret_cast<void*>(0x3) && p != reinterpret_cast<void*>(-1)) {
                return p;
            }
        }
        return reinterpret_cast<void*>(GetProcAddress(glMod, name));
    }
    return nullptr;
#else
    using PFN_eglGetCurrentContext = void* (*)();
    using PFN_eglGetProcAddress = void* (*)(const char*);
    using PFN_glXGetProcAddress = void* (*)(const unsigned char*);

    static void* eglHandle = []() -> void* {
        for (const char* so : {"libEGL.so.1", "libEGL.so"}) {
            if (void* h = dlopen(so, RTLD_NOLOAD | RTLD_LAZY)) return h;
        }
        for (const char* so : {"libEGL.so.1", "libEGL.so"}) {
            if (void* h = dlopen(so, RTLD_LAZY | RTLD_LOCAL)) return h;
        }
        return nullptr;
    }();

    static void* glHandle = []() -> void* {
        for (const char* so : {"libGL.so.1", "libGL.so", "libOpenGL.so.0"}) {
            if (void* h = dlopen(so, RTLD_NOLOAD | RTLD_LAZY)) return h;
        }
        for (const char* so : {"libGL.so.1", "libGL.so", "libOpenGL.so.0"}) {
            if (void* h = dlopen(so, RTLD_LAZY | RTLD_LOCAL)) return h;
        }
        return nullptr;
    }();

    if (eglHandle) {
        auto eglCurr = reinterpret_cast<PFN_eglGetCurrentContext>(dlsym(eglHandle, "eglGetCurrentContext"));
        auto eglProc = reinterpret_cast<PFN_eglGetProcAddress>(dlsym(eglHandle, "eglGetProcAddress"));
        if (eglCurr && eglCurr() != nullptr && eglProc) {
            if (void* p = eglProc(name)) return p;
        }
    }
    if (glHandle) {
        if (void* p = dlsym(glHandle, name)) return p;
        auto glxProc = reinterpret_cast<PFN_glXGetProcAddress>(dlsym(glHandle, "glXGetProcAddressARB"));
        if (!glxProc) glxProc = reinterpret_cast<PFN_glXGetProcAddress>(dlsym(glHandle, "glXGetProcAddress"));
        if (glxProc) {
            if (void* p = glxProc(reinterpret_cast<const unsigned char*>(name))) return p;
        }
    }
    return dlsym(RTLD_DEFAULT, name);
#endif
}
#endif // !__APPLE__

std::mutex g_fallbackMutex;
std::vector<rcp<Font>> g_fallbackFonts;
bool g_systemFallbacksLoaded = false;

rcp<Font> fallbackFontProc(
    const rive::Unichar /*missing*/,
    const uint32_t fallbackIndex,
    const rive::Font* /*callingFont*/)
{
    std::lock_guard<std::mutex> lock(g_fallbackMutex);
    if (fallbackIndex < g_fallbackFonts.size()) {
        return g_fallbackFonts[fallbackIndex];
    }
    return nullptr;
}

void ensureSystemFallbackFonts() {
    std::lock_guard<std::mutex> lock(g_fallbackMutex);
    Font::gFallbackProc = fallbackFontProc;
    if (g_systemFallbacksLoaded) return;
    g_systemFallbacksLoaded = true;

#ifdef _WIN32
    const char* candidates[] = {
        "C:\\Windows\\Fonts\\segoeui.ttf",
        "C:\\Windows\\Fonts\\seguisym.ttf",
        "C:\\Windows\\Fonts\\arial.ttf",
    };
#elif defined(__APPLE__)
    const char* candidates[] = {
        "/System/Library/Fonts/SFNS.ttf",
        "/System/Library/Fonts/HelveticaNeue.ttc",
        "/System/Library/Fonts/Supplemental/Arial.ttf",
        "/System/Library/Fonts/Apple Symbols.ttf",
    };
#else
    const char* candidates[] = {
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf",
        "/usr/share/fonts/noto/NotoSans-Regular.ttf",
        "/usr/share/fonts/google-noto/NotoSans-Regular.ttf",
        "/usr/share/fonts/TTF/DejaVuSans.ttf",
    };
#endif
    for (const char* path : candidates) {
        std::ifstream f(path, std::ios::binary | std::ios::ate);
        if (!f) continue;
        const auto len = static_cast<size_t>(f.tellg());
        if (len == 0 || len > 32 * 1024 * 1024) continue;
        f.seekg(0);
        std::vector<uint8_t> bytes(len);
        if (!f.read(reinterpret_cast<char*>(bytes.data()), static_cast<std::streamsize>(len))) continue;
        if (auto font = HBFont::Decode(std::move(bytes))) {
            g_fallbackFonts.push_back(std::move(font));
        }
    }
}

class StbRiveFactory final : public Factory {
public:
    explicit StbRiveFactory(RenderContext* ctx) : m_ctx(ctx) {}

    rcp<RenderBuffer> makeRenderBuffer(
        RenderBufferType type,
        RenderBufferFlags flags,
        size_t sizeInBytes) override
    {
        return m_ctx->makeRenderBuffer(type, flags, sizeInBytes);
    }

    rcp<RenderShader> makeLinearGradient(
        float sx, float sy, float ex, float ey,
        const ColorInt colors[], const float stops[], size_t count) override
    {
        return m_ctx->makeLinearGradient(sx, sy, ex, ey, colors, stops, count);
    }

    rcp<RenderShader> makeRadialGradient(
        float cx, float cy, float radius,
        const ColorInt colors[], const float stops[], size_t count) override
    {
        return m_ctx->makeRadialGradient(cx, cy, radius, colors, stops, count);
    }

    rcp<RenderShader> makeAngularGradient(
        const ColorInt colors[], const float stops[], size_t count) override
    {
        return m_ctx->makeAngularGradient(colors, stops, count);
    }

    rcp<RenderPath> makeRenderPath(RawPath& rawPath, FillRule fillRule) override {
        return m_ctx->makeRenderPath(rawPath, fillRule);
    }

    rcp<RenderPath> makeEmptyRenderPath() override {
        return m_ctx->makeEmptyRenderPath();
    }

    rcp<RenderPaint> makeRenderPaint() override {
        return m_ctx->makeRenderPaint();
    }

    rcp<RenderImage> decodeImage(Span<const uint8_t> encodedBytes) override {
        int w = 0, h = 0, ch = 0;
        stbi_uc* pixels = stbi_load_from_memory(
            encodedBytes.data(),
            static_cast<int>(encodedBytes.size()),
            &w, &h, &ch, 4);
        if (!pixels || w <= 0 || h <= 0) {
            if (pixels) stbi_image_free(pixels);
            return nullptr;
        }
        const size_t pixelCount = static_cast<size_t>(w) * static_cast<size_t>(h);
        for (size_t i = 0; i < pixelCount; ++i) {
            uint8_t* px = pixels + i * 4;
            const uint32_t a = px[3];
            if (a == 0) {
                px[0] = px[1] = px[2] = 0;
            } else if (a < 255) {
                px[0] = static_cast<uint8_t>((px[0] * a + 127) / 255);
                px[1] = static_cast<uint8_t>((px[1] * a + 127) / 255);
                px[2] = static_cast<uint8_t>((px[2] * a + 127) / 255);
            }
        }
        rcp<RenderImage> img = m_ctx->makeImageFromPixels(
            static_cast<uint32_t>(w),
            static_cast<uint32_t>(h),
            Span<const uint8_t>(pixels, pixelCount * 4));
        stbi_image_free(pixels);
        return img;
    }

protected:
    rcp<RenderImage> onMakeImageFromPixels(
        uint32_t width, uint32_t height, Span<const uint8_t> rgbaPremul) override
    {
        return m_ctx->makeImageFromPixels(width, height, rgbaPremul);
    }

private:
    RenderContext* m_ctx;
};

class TrackingAssetLoader final : public FileAssetLoader {
public:
    std::unordered_map<std::string, ImageAsset*> imageAssets;
    std::vector<std::string> imageAssetOrder;

    bool loadContents(
        FileAsset& asset,
        Span<const uint8_t> inBandBytes,
        Factory* /*factory*/) override
    {
        if (asset.is<ImageAsset>()) {
            auto* imgAsset = asset.as<ImageAsset>();
            const std::string& key = imgAsset->name();
            if (imageAssets.find(key) == imageAssets.end()) {
                imageAssetOrder.push_back(key);
            }
            imageAssets[key] = imgAsset;
            // Let Rive decode in-band images through StbRiveFactory; claim out-of-band assets cleanly.
            return inBandBytes.empty();
        }
        return false;
    }
};

struct NativeRiveSession {
    std::unique_ptr<RenderContext> ctx;
    std::unique_ptr<StbRiveFactory> factory;
    rcp<TrackingAssetLoader> assetLoader;
    rcp<File> file;
    std::unique_ptr<ArtboardInstance> artboard;
    std::unique_ptr<StateMachineInstance> stateMachine;
    rcp<ViewModelInstance> viewModelInstance;
    rcp<RenderTarget> target;
#ifdef __APPLE__
    kittytune::rive_metal::MetalBackendState* metalState = nullptr;
#endif
    uint32_t width = 0;
    uint32_t height = 0;

    std::vector<std::pair<std::string, ViewModelInstanceTrigger*>> triggers;
    std::unordered_map<ViewModelInstanceTrigger*, uint32_t> lastTriggerCounts;
    std::unordered_map<std::string, ViewModelInstanceBoolean*> booleans;
    std::unordered_map<std::string, ViewModelInstanceString*> strings;

    void indexViewModel(ViewModelInstance* vmi, const std::string& prefix) {
        if (!vmi) return;
        for (const auto& prop : vmi->propertyValues()) {
            if (!prop) continue;
            const std::string& rawName = prop->name();
            std::string fullName = prefix.empty() ? rawName : (prefix + "." + rawName);
            if (prop->is<ViewModelInstanceTrigger>()) {
                auto* trig = prop->as<ViewModelInstanceTrigger>();
                triggers.emplace_back(rawName, trig);
                if (!prefix.empty()) {
                    triggers.emplace_back(fullName, trig);
                }
                lastTriggerCounts[trig] = trig->propertyValue();
            } else if (prop->is<ViewModelInstanceBoolean>()) {
                auto* b = prop->as<ViewModelInstanceBoolean>();
                booleans[rawName] = b;
                if (!prefix.empty()) booleans[fullName] = b;
            } else if (prop->is<ViewModelInstanceString>()) {
                auto* s = prop->as<ViewModelInstanceString>();
                strings[rawName] = s;
                if (!prefix.empty()) strings[fullName] = s;
            } else if (prop->is<ViewModelInstanceViewModel>()) {
                auto* nested = prop->as<ViewModelInstanceViewModel>();
                if (nested->referenceViewModelInstance()) {
                    indexViewModel(nested->referenceViewModelInstance().get(), fullName);
                }
            }
        }
    }

    std::vector<std::string> collectFiredTriggers() {
        std::vector<std::string> fired;
        std::unordered_map<ViewModelInstanceTrigger*, uint32_t> updatedCounts;
        for (const auto& [name, trig] : triggers) {
            if (!trig) continue;
            uint32_t cur = trig->propertyValue();
            uint32_t prev = lastTriggerCounts[trig];
            if (cur != prev) {
                fired.push_back(name);
                updatedCounts[trig] = cur;
            }
        }
        for (const auto& [trig, cur] : updatedCounts) {
            lastTriggerCounts[trig] = cur;
        }
        if (stateMachine) {
            const std::size_t evCount = stateMachine->reportedEventCount();
            for (std::size_t i = 0; i < evCount; ++i) {
                const auto rep = stateMachine->reportedEventAt(i);
                if (rep.event() && !rep.event()->name().empty()) {
                    fired.push_back(rep.event()->name());
                }
            }
        }
        return fired;
    }

    void restoreGlStateForSkia() {
#ifndef __APPLE__
        if (!ctx) return;
        ctx->static_impl_cast<RenderContextGLImpl>()->unbindGLInternalResources();
        glDisable(GL_SCISSOR_TEST);
        glDisable(GL_DEPTH_TEST);
        glDisable(GL_STENCIL_TEST);
        glDisable(GL_CULL_FACE);
        if (GLAD_GL_version_es || GLAD_IS_GL_VERSION_AT_LEAST(4, 3)) {
            glDisable(GL_PRIMITIVE_RESTART_FIXED_INDEX);
        }
        glFrontFace(GL_CCW);
        glColorMask(GL_TRUE, GL_TRUE, GL_TRUE, GL_TRUE);
        if (GLAD_GL_ANGLE_provoking_vertex && glad_glProvokingVertexANGLE) {
            glad_glProvokingVertexANGLE(GL_LAST_VERTEX_CONVENTION_ANGLE);
        }
        while (glGetError() != GL_NO_ERROR) {}
#endif
    }
};

std::string jstringToStd(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* utf = env->GetStringUTFChars(s, nullptr);
    if (!utf) return {};
    std::string out(utf);
    env->ReleaseStringUTFChars(s, utf);
    return out;
}

std::string joinLines(const std::vector<std::string>& lines) {
    std::string out;
    for (size_t i = 0; i < lines.size(); ++i) {
        if (i > 0) out.push_back('\n');
        out += lines[i];
    }
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeCreateOnCurrentGlContext(
    JNIEnv* /*env*/,
    jobject /*thiz*/)
{
#ifdef __APPLE__
    return 0L;
#else
    if (!gladLoadCustomLoader(reinterpret_cast<GLADloadfunc>(resolveGlProc))) {
        return 0L;
    }
    std::unique_ptr<RenderContext> ctx = RenderContextGLImpl::MakeContext();
    if (!ctx) {
        return 0L;
    }
    {
        std::lock_guard<std::mutex> lock(g_fallbackMutex);
        Font::gFallbackProc = fallbackFontProc;
    }

    auto* session = new NativeRiveSession();
    session->factory = std::make_unique<StbRiveFactory>(ctx.get());
    session->ctx = std::move(ctx);
    session->restoreGlStateForSkia();
    return reinterpret_cast<jlong>(session);
#endif
}

JNIEXPORT jlong JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeCreateOnMetalDevice(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong metalDevicePtr)
{
#ifdef __APPLE__
    std::unique_ptr<RenderContext> ctx;
    kittytune::rive_metal::MetalBackendState* metalState = nullptr;
    if (!kittytune::rive_metal::createContext(metalDevicePtr, ctx, metalState) || !ctx || !metalState) {
        return 0L;
    }
    {
        std::lock_guard<std::mutex> lock(g_fallbackMutex);
        Font::gFallbackProc = fallbackFontProc;
    }

    auto* session = new NativeRiveSession();
    session->factory = std::make_unique<StbRiveFactory>(ctx.get());
    session->ctx = std::move(ctx);
    session->metalState = metalState;
    return reinterpret_cast<jlong>(session);
#else
    (void)metalDevicePtr;
    return 0L;
#endif
}

JNIEXPORT void JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativePreloadSystemFallbackFonts(
    JNIEnv* /*env*/,
    jobject /*thiz*/)
{
    ensureSystemFallbackFonts();
}

JNIEXPORT jboolean JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeRegisterFallbackFont(
    JNIEnv* env,
    jobject /*thiz*/,
    jbyteArray fontBytes)
{
    if (!fontBytes) return JNI_FALSE;
    const jsize len = env->GetArrayLength(fontBytes);
    if (len <= 0) return JNI_FALSE;
    std::vector<uint8_t> buf(static_cast<size_t>(len));
    env->GetByteArrayRegion(fontBytes, 0, len, reinterpret_cast<jbyte*>(buf.data()));
    if (env->ExceptionCheck()) return JNI_FALSE;

    if (auto font = HBFont::Decode(std::move(buf))) {
        std::lock_guard<std::mutex> lock(g_fallbackMutex);
        Font::gFallbackProc = fallbackFontProc;
        // Prepend custom bundled font ahead of OS fallback fonts.
        g_fallbackFonts.insert(g_fallbackFonts.begin(), std::move(font));
        return JNI_TRUE;
    }
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeResizeTargetTexture(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle,
    jint width,
    jint height)
{
#ifdef __APPLE__
    (void)handle;
    (void)width;
    (void)height;
    return 0;
#else
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->ctx || width <= 0 || height <= 0) return 0;

    const uint32_t w = static_cast<uint32_t>(width);
    const uint32_t h = static_cast<uint32_t>(height);

    GLuint texId = 0;
    glGenTextures(1, &texId);
    if (texId == 0) return 0;

    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, texId);
    glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, static_cast<GLsizei>(w), static_cast<GLsizei>(h));
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glBindTexture(GL_TEXTURE_2D, 0);

    auto glTarget = make_rcp<TextureRenderTargetGL>(w, h);
    glTarget->setBottomUp(false);
    glTarget->setTargetTexture(texId);
    s->target = std::move(glTarget);
    s->width = w;
    s->height = h;

    // Initialize target texture pixels to transparent immediately.
    auto* glImpl = s->ctx->static_impl_cast<RenderContextGLImpl>();
    glImpl->invalidateGLState();
    s->ctx->beginFrame({
        .renderTargetWidth = w,
        .renderTargetHeight = h,
        .clearColor = 0x00000000,
    });
    s->ctx->flush({ .renderTarget = s->target.get() });
    s->restoreGlStateForSkia();

    return static_cast<jint>(texId);
#endif
}

JNIEXPORT jlong JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeResizeMetalTargetTexture(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle,
    jint width,
    jint height)
{
#ifdef __APPLE__
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->ctx || !s->metalState || width <= 0 || height <= 0) return 0L;

    const uint32_t w = static_cast<uint32_t>(width);
    const uint32_t h = static_cast<uint32_t>(height);
    int64_t texturePtr = 0;
    if (!kittytune::rive_metal::resizeTargetTexture(
            s->ctx.get(), s->metalState, w, h, s->target, texturePtr)) {
        return 0L;
    }
    s->width = w;
    s->height = h;
    return static_cast<jlong>(texturePtr);
#else
    (void)handle;
    (void)width;
    (void)height;
    return 0L;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeLoadRivBytes(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jbyteArray rivBytes)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->factory || !rivBytes) return JNI_FALSE;

    const jsize len = env->GetArrayLength(rivBytes);
    if (len <= 0) return JNI_FALSE;

    std::vector<uint8_t> bytes(static_cast<size_t>(len));
    env->GetByteArrayRegion(rivBytes, 0, len, reinterpret_cast<jbyte*>(bytes.data()));
    if (env->ExceptionCheck()) return JNI_FALSE;

    s->stateMachine.reset();
    s->artboard.reset();
    s->viewModelInstance = nullptr;
    s->triggers.clear();
    s->lastTriggerCounts.clear();
    s->booleans.clear();
    s->strings.clear();
    s->file = nullptr;

    s->assetLoader = make_rcp<TrackingAssetLoader>();
    ImportResult importRes = ImportResult::success;
    s->file = File::import(
        Span<const uint8_t>(bytes.data(), bytes.size()),
        s->factory.get(),
        &importRes,
        s->assetLoader);
    s->restoreGlStateForSkia();
    return (s->file != nullptr && importRes == ImportResult::success) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeListImageAssetNames(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->assetLoader) return env->NewStringUTF("");
    return env->NewStringUTF(joinLines(s->assetLoader->imageAssetOrder).c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeSetImagePixelsRgba(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jstring assetName,
    jint width,
    jint height,
    jbyteArray rgbaPremulBytes)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->ctx || !s->assetLoader || !assetName || !rgbaPremulBytes || width <= 0 || height <= 0) {
        return JNI_FALSE;
    }

    const std::string key = jstringToStd(env, assetName);
    auto it = s->assetLoader->imageAssets.find(key);
    if (it == s->assetLoader->imageAssets.end() || !it->second) {
        return JNI_FALSE;
    }

    const jsize len = env->GetArrayLength(rgbaPremulBytes);
    const size_t expected = static_cast<size_t>(width) * static_cast<size_t>(height) * 4;
    if (static_cast<size_t>(len) < expected) return JNI_FALSE;

    jbyte* ptr = env->GetByteArrayElements(rgbaPremulBytes, nullptr);
    if (!ptr) return JNI_FALSE;

#ifdef __APPLE__
    kittytune::rive_metal::ScopedAutoreleasePool pool;
#endif
    rcp<RenderImage> img = s->ctx->makeImageFromPixels(
        static_cast<uint32_t>(width),
        static_cast<uint32_t>(height),
        Span<const uint8_t>(reinterpret_cast<const uint8_t*>(ptr), expected));
    env->ReleaseByteArrayElements(rgbaPremulBytes, ptr, JNI_ABORT);
    s->restoreGlStateForSkia();

    if (!img) return JNI_FALSE;
    it->second->renderImage(std::move(img));
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeSelectArtboard(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jstring artboardName)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->file) return JNI_FALSE;

    s->stateMachine.reset();
    s->artboard.reset();
    s->viewModelInstance = nullptr;
    s->triggers.clear();
    s->lastTriggerCounts.clear();
    s->booleans.clear();
    s->strings.clear();

    const std::string name = jstringToStd(env, artboardName);
    if (!name.empty()) {
        s->artboard = s->file->artboardNamed(name);
    }
    if (!s->artboard) {
        s->artboard = s->file->artboardDefault();
    }
    if (!s->artboard) return JNI_FALSE;

    s->stateMachine = s->artboard->defaultStateMachine();
    if (!s->stateMachine && s->artboard->stateMachineCount() > 0) {
        s->stateMachine = s->artboard->stateMachineAt(0);
    }

    s->viewModelInstance = s->file->createDefaultViewModelInstance(s->artboard.get());
    if (s->viewModelInstance) {
        if (s->stateMachine) {
            s->stateMachine->bindViewModelInstance(s->viewModelInstance);
        }
        s->artboard->bindViewModelInstance(s->viewModelInstance);
        s->indexViewModel(s->viewModelInstance.get(), "");
    }

    if (s->stateMachine) {
        s->stateMachine->advanceAndApply(0.0f);
    } else {
        s->artboard->advance(0.0f);
    }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeSetTextRun(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jstring key,
    jstring value)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->artboard || !key || !value) return;

    const std::string k = jstringToStd(env, key);
    const std::string v = jstringToStd(env, value);
    if (auto* run = s->artboard->find<TextValueRun>(k)) {
        run->text(v);
    }
    auto it = s->strings.find(k);
    if (it != s->strings.end() && it->second) {
        it->second->propertyValue(v);
    }
}

JNIEXPORT void JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeSetBoolean(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jstring name,
    jboolean value)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !name) return;

    const std::string k = jstringToStd(env, name);
    auto it = s->booleans.find(k);
    if (it != s->booleans.end() && it->second) {
        it->second->propertyValue(value == JNI_TRUE);
    }
}

JNIEXPORT jstring JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativePointerEvent(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jint action,
    jfloat normX,
    jfloat normY)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->artboard || !s->stateMachine || s->width == 0 || s->height == 0) {
        return env->NewStringUTF("0");
    }

    const Mat2D align = computeAlignment(
        Fit::contain,
        Alignment::center,
        AABB(0.0f, 0.0f, static_cast<float>(s->width), static_cast<float>(s->height)),
        s->artboard->bounds());
    const Vec2D pt = align.invertOrIdentity() * Vec2D(
        normX * static_cast<float>(s->width),
        normY * static_cast<float>(s->height));

    HitResult hit = HitResult::none;
    switch (action) {
        case 0: hit = s->stateMachine->pointerDown(pt, 0); break;
        case 1: hit = s->stateMachine->pointerMove(pt, 0.0f, 0); break;
        case 2: hit = s->stateMachine->pointerUp(pt, 0); break;
        default: break;
    }
    s->stateMachine->advanceAndApply(0.0f);

    std::vector<std::string> out;
    out.push_back(hit != HitResult::none ? "1" : "0");
    for (auto& trig : s->collectFiredTriggers()) {
        out.push_back(std::move(trig));
    }
    return env->NewStringUTF(joinLines(out).c_str());
}

JNIEXPORT jstring JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeRenderToTarget(
    JNIEnv* env,
    jobject /*thiz*/,
    jlong handle,
    jfloat dtSeconds)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s || !s->ctx || !s->target || !s->artboard || s->width == 0 || s->height == 0) {
        return env->NewStringUTF("");
    }

#ifdef __APPLE__
    if (!kittytune::rive_metal::renderFrame(
            s->ctx.get(),
            s->metalState,
            s->target.get(),
            s->artboard.get(),
            s->stateMachine.get(),
            s->width,
            s->height,
            dtSeconds)) {
        return env->NewStringUTF("");
    }
#else
    const float dt = std::clamp(dtSeconds, 0.0f, 0.1f);
    if (s->stateMachine) {
        s->stateMachine->advanceAndApply(dt);
    } else {
        s->artboard->advance(dt);
    }

    auto* glImpl = s->ctx->static_impl_cast<RenderContextGLImpl>();
    glImpl->invalidateGLState();
    s->ctx->beginFrame({
        .renderTargetWidth = s->width,
        .renderTargetHeight = s->height,
        .clearColor = 0x00000000,
    });
    RiveRenderer renderer(s->ctx.get());
    renderer.save();
    renderer.transform(computeAlignment(
        Fit::contain,
        Alignment::center,
        AABB(0.0f, 0.0f, static_cast<float>(s->width), static_cast<float>(s->height)),
        s->artboard->bounds()));
    s->artboard->draw(&renderer);
    renderer.restore();
    s->ctx->flush({ .renderTarget = s->target.get() });
    s->restoreGlStateForSkia();
#endif

    auto fired = s->collectFiredTriggers();
    return env->NewStringUTF(joinLines(fired).c_str());
}

JNIEXPORT void JNICALL
Java_com_alananasss_kittytune_ui_yearlyplayback_NativeRiveBridge_nativeDestroy(
    JNIEnv* /*env*/,
    jobject /*thiz*/,
    jlong handle)
{
    auto* s = reinterpret_cast<NativeRiveSession*>(handle);
    if (!s) return;
#ifdef __APPLE__
    kittytune::rive_metal::ScopedAutoreleasePool pool;
#endif
    s->stateMachine.reset();
    s->artboard.reset();
    s->viewModelInstance = nullptr;
    s->target = nullptr;
    s->file = nullptr;
    s->factory.reset();
    s->ctx.reset();
#ifdef __APPLE__
    kittytune::rive_metal::destroyState(s->metalState);
#endif
    delete s;
}

} // extern "C"
