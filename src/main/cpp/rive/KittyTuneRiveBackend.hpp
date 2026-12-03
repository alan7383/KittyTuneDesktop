#pragma once

#include <cstdint>
#include <memory>

#include "rive/refcnt.hpp"
#include "rive/renderer/texture.hpp"
#include "rive/renderer/render_target.hpp"

namespace rive {
class ArtboardInstance;
class StateMachineInstance;
}

namespace rive::gpu {
class RenderContext;
}

namespace kittytune::rive_metal {

struct MetalBackendState;

struct ScopedAutoreleasePool {
    void* pool = nullptr;
    ScopedAutoreleasePool();
    ~ScopedAutoreleasePool();
    ScopedAutoreleasePool(const ScopedAutoreleasePool&) = delete;
    ScopedAutoreleasePool& operator=(const ScopedAutoreleasePool&) = delete;
};

bool createContext(
    int64_t metalDevicePtr,
    std::unique_ptr<rive::gpu::RenderContext>& outCtx,
    MetalBackendState*& outState);

bool resizeTargetTexture(
    rive::gpu::RenderContext* ctx,
    MetalBackendState* state,
    uint32_t width,
    uint32_t height,
    rive::rcp<rive::gpu::RenderTarget>& outTarget,
    int64_t& outTexturePtr);

bool renderFrame(
    rive::gpu::RenderContext* ctx,
    MetalBackendState* state,
    rive::gpu::RenderTarget* target,
    rive::ArtboardInstance* artboard,
    rive::StateMachineInstance* stateMachine,
    uint32_t width,
    uint32_t height,
    float dtSeconds);

void destroyState(MetalBackendState*& state);

} // namespace kittytune::rive_metal
