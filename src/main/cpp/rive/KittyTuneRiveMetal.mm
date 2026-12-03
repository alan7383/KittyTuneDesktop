#ifdef __APPLE__

#include "KittyTuneRiveBackend.hpp"

#import <Metal/Metal.h>
#import <Foundation/Foundation.h>

#include <algorithm>
#include <cstdint>

#include "rive/artboard.hpp"
#include "rive/animation/state_machine_instance.hpp"
#include "rive/renderer/texture.hpp"
#include "rive/renderer/metal/render_context_metal_impl.h"
#include "rive/renderer/rive_renderer.hpp"

extern "C" void* objc_autoreleasePoolPush(void);
extern "C" void objc_autoreleasePoolPop(void* pool);

namespace kittytune::rive_metal {

ScopedAutoreleasePool::ScopedAutoreleasePool() : pool(objc_autoreleasePoolPush()) {}

ScopedAutoreleasePool::~ScopedAutoreleasePool() {
    if (pool != nullptr) {
        objc_autoreleasePoolPop(pool);
        pool = nullptr;
    }
}

struct MetalBackendState {
    id<MTLDevice> gpu = nil;
    id<MTLCommandQueue> queue = nil;
};

bool createContext(
    int64_t metalDevicePtr,
    std::unique_ptr<rive::gpu::RenderContext>& outCtx,
    MetalBackendState*& outState)
{
    @autoreleasepool {
        id<MTLDevice> gpu = metalDevicePtr != 0
            ? (__bridge id<MTLDevice>)reinterpret_cast<void*>(metalDevicePtr)
            : MTLCreateSystemDefaultDevice();
        if (gpu == nil) {
            return false;
        }

        id<MTLCommandQueue> queue = [gpu newCommandQueue];
        if (queue == nil) {
            return false;
        }

        rive::gpu::RenderContextMetalImpl::ContextOptions opts;
        opts.shaderCompilationMode = rive::gpu::ShaderCompilationMode::standard;
        auto ctx = rive::gpu::RenderContextMetalImpl::MakeContext(gpu, opts);
        if (!ctx) {
            return false;
        }
        ctx->static_impl_cast<rive::gpu::RenderContextMetalImpl>()->setCommandQueue(queue);

        auto* state = new MetalBackendState();
        state->gpu = gpu;
        state->queue = queue;

        outCtx = std::move(ctx);
        outState = state;
        return true;
    }
}

bool resizeTargetTexture(
    rive::gpu::RenderContext* ctx,
    MetalBackendState* state,
    uint32_t width,
    uint32_t height,
    rive::rcp<rive::gpu::RenderTarget>& outTarget,
    int64_t& outTexturePtr)
{
    if (!ctx || !state || state->gpu == nil || state->queue == nil || width == 0 || height == 0) {
        return false;
    }

    @autoreleasepool {
        auto* metalImpl = ctx->static_impl_cast<rive::gpu::RenderContextMetalImpl>();
        rive::rcp<rive::gpu::RenderTargetMetal> rt = metalImpl->makeRenderTarget(
            MTLPixelFormatBGRA8Unorm,
            width,
            height);
        if (!rt) {
            return false;
        }

        MTLTextureDescriptor* desc = [MTLTextureDescriptor
            texture2DDescriptorWithPixelFormat:MTLPixelFormatBGRA8Unorm
                                         width:width
                                        height:height
                                     mipmapped:NO];
        desc.usage = MTLTextureUsageRenderTarget | MTLTextureUsageShaderRead;
        desc.storageMode = MTLStorageModePrivate;

        id<MTLTexture> texture = [state->gpu newTextureWithDescriptor:desc];
        if (texture == nil) {
            return false;
        }

        rt->setTargetTexture(texture);

        id<MTLCommandBuffer> cmdBuf = [state->queue commandBuffer];
        if (cmdBuf == nil) {
            return false;
        }

        ctx->beginFrame({
            .renderTargetWidth = width,
            .renderTargetHeight = height,
            .clearColor = 0x00000000,
        });
        ctx->flush({
            .renderTarget = rt.get(),
            .externalCommandBuffer = (__bridge void*)cmdBuf,
        });
        [cmdBuf commit];
        [cmdBuf waitUntilCompleted];

        outTarget = rt;
        outTexturePtr = reinterpret_cast<int64_t>((__bridge void*)texture);
        return outTexturePtr != 0;
    }
}

bool renderFrame(
    rive::gpu::RenderContext* ctx,
    MetalBackendState* state,
    rive::gpu::RenderTarget* target,
    rive::ArtboardInstance* artboard,
    rive::StateMachineInstance* stateMachine,
    uint32_t width,
    uint32_t height,
    float dtSeconds)
{
    if (!ctx || !state || state->queue == nil || !target || !artboard || width == 0 || height == 0) {
        return false;
    }

    @autoreleasepool {
        const float dt = std::clamp(dtSeconds, 0.0f, 0.1f);
        if (stateMachine) {
            stateMachine->advanceAndApply(dt);
        } else {
            artboard->advance(dt);
        }

        id<MTLCommandBuffer> cmdBuf = [state->queue commandBuffer];
        if (cmdBuf == nil) {
            return false;
        }

        ctx->beginFrame({
            .renderTargetWidth = width,
            .renderTargetHeight = height,
            .clearColor = 0x00000000,
        });

        rive::RiveRenderer renderer(ctx);
        renderer.save();
        renderer.transform(rive::computeAlignment(
            rive::Fit::contain,
            rive::Alignment::center,
            rive::AABB(0.0f, 0.0f, static_cast<float>(width), static_cast<float>(height)),
            artboard->bounds()));
        artboard->draw(&renderer);
        renderer.restore();

        ctx->flush({
            .renderTarget = target,
            .externalCommandBuffer = (__bridge void*)cmdBuf,
        });
        [cmdBuf commit];
        [cmdBuf waitUntilCompleted];
        return true;
    }
}

void destroyState(MetalBackendState*& state) {
    if (!state) return;
    @autoreleasepool {
        state->queue = nil;
        state->gpu = nil;
        delete state;
        state = nullptr;
    }
}

} // namespace kittytune::rive_metal

#endif // __APPLE__
