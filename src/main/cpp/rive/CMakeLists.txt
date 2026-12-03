cmake_minimum_required(VERSION 3.18)

project(kittytune_rive LANGUAGES C CXX)
if(APPLE)
    enable_language(OBJC OBJCXX)
endif()

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_VISIBILITY_INLINES_HIDDEN ON)

if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release CACHE STRING "Build type" FORCE)
endif()

find_package(Python3 REQUIRED COMPONENTS Interpreter)

# Locate JNI headers cleanly (respecting JAVA_HOME if passed from Gradle or environment).
if(DEFINED JAVA_HOME AND NOT "${JAVA_HOME}" STREQUAL "")
    set(ENV{JAVA_HOME} "${JAVA_HOME}")
endif()
find_package(JNI REQUIRED)

set(RIVE_DEPS_ROOT "" CACHE PATH "Optional root directory containing pre-fetched Rive runtime and dependencies")

include(FetchContent)

function(kittytune_resolve_dep out_var name subdir_candidates git_repo git_tag)
    if(RIVE_DEPS_ROOT AND EXISTS "${RIVE_DEPS_ROOT}")
        foreach(sub IN LISTS subdir_candidates)
            if(EXISTS "${RIVE_DEPS_ROOT}/${sub}")
                set(${out_var} "${RIVE_DEPS_ROOT}/${sub}" PARENT_SCOPE)
                return()
            endif()
        endforeach()
    endif()

    # Check if already populated in FETCHCONTENT_BASE_DIR so incremental/offline builds stay fast.
    string(TOLOWER "${name}" lower_name)
    set(_cached_src "${FETCHCONTENT_BASE_DIR}/${lower_name}-src")
    if(EXISTS "${_cached_src}" AND NOT EXISTS "${_cached_src}/.git_incomplete")
        set(FETCHCONTENT_SOURCE_DIR_${name} "${_cached_src}" CACHE PATH "" FORCE)
    endif()

    FetchContent_Declare(
        ${name}
        GIT_REPOSITORY "${git_repo}"
        GIT_TAG "${git_tag}"
        GIT_SHALLOW FALSE
        SOURCE_SUBDIR "__kittytune_skip_subdir__"
        USES_TERMINAL_DOWNLOAD TRUE
    )
    FetchContent_MakeAvailable(${name})
    set(${out_var} "${${lower_name}_SOURCE_DIR}" PARENT_SCOPE)
endfunction()

set(_rive_candidates "rive-runtime;rive_runtime;rive")
set(_hb_candidates "harfbuzz;rive-app_harfbuzz_rive_13.1.1;rive_harfbuzz")
set(_sb_candidates "SheenBidi;sheenbidi;Tehreer_SheenBidi_v2.6")
set(_yoga_candidates "yoga;rive-app_yoga_rive_yoga_b40b7659aa14")
set(_ply_candidates "ply;dabeaz_ply_3.11")
set(_stb_candidates "stb;nothings_stb")

kittytune_resolve_dep(RIVE_RUNTIME_DIR rive_runtime "${_rive_candidates}" "https://github.com/rive-app/rive-runtime.git" "991c8a6fae0031b5c23600d298c217761b9976c1")
kittytune_resolve_dep(HARFBUZZ_DIR rive_harfbuzz_src "${_hb_candidates}" "https://github.com/rive-app/harfbuzz.git" "rive_13.1.1")
kittytune_resolve_dep(SHEENBIDI_DIR rive_sheenbidi_src "${_sb_candidates}" "https://github.com/Tehreer/SheenBidi.git" "v2.6")
kittytune_resolve_dep(YOGA_DIR rive_yoga_src "${_yoga_candidates}" "https://github.com/rive-app/yoga.git" "rive_yoga_b40b7659aa14")
kittytune_resolve_dep(PLY_DIR rive_ply_src "${_ply_candidates}" "https://github.com/dabeaz/ply.git" "3.11")
kittytune_resolve_dep(STB_DIR rive_stb_src "${_stb_candidates}" "https://github.com/nothings/stb.git" "6b5799bae8a1fe3792691ef4b72ae26434c3e799")

message(STATUS "Rive runtime: ${RIVE_RUNTIME_DIR}")
message(STATUS "HarfBuzz:     ${HARFBUZZ_DIR}")
message(STATUS "SheenBidi:    ${SHEENBIDI_DIR}")
message(STATUS "Yoga:         ${YOGA_DIR}")
message(STATUS "PLY:          ${PLY_DIR}")
message(STATUS "STB:          ${STB_DIR}")

function(kittytune_add_force_include target)
    foreach(hdr IN LISTS ARGN)
        if(MSVC)
            target_compile_options(${target} PRIVATE "/FI${hdr}")
        else()
            target_compile_options(${target} PRIVATE "SHELL:-include ${hdr}")
        endif()
    endforeach()
endfunction()

# ---------------------------------------------------------------------------
# 1. Generate Rive PLS shaders (GLSL headers + macOS Metal metallib)
# ---------------------------------------------------------------------------
set(PLS_GEN_ROOT "${CMAKE_CURRENT_BINARY_DIR}/generated-include")
set(PLS_SHADERS_OUT "${PLS_GEN_ROOT}/generated/shaders")
file(MAKE_DIRECTORY "${PLS_SHADERS_OUT}")

set(SHADER_SRC_DIR "${RIVE_RUNTIME_DIR}/renderer/src/shaders")
file(GLOB SHADER_INPUTS
    "${SHADER_SRC_DIR}/*.glsl"
    "${SHADER_SRC_DIR}/*.vert"
    "${SHADER_SRC_DIR}/*.frag"
)

set(SHADER_OUTPUTS)
foreach(in_file IN LISTS SHADER_INPUTS)
    get_filename_component(fname "${in_file}" NAME)
    list(APPEND SHADER_OUTPUTS
        "${PLS_SHADERS_OUT}/${fname}.hpp"
        "${PLS_SHADERS_OUT}/${fname}.exports.h"
    )
    if(fname MATCHES "\\.glsl$")
        string(REGEX REPLACE "\\.glsl$" ".minified.glsl" min_name "${fname}")
    elseif(fname MATCHES "\\.vert$")
        string(REGEX REPLACE "\\.vert$" ".minified.vert" min_name "${fname}")
    elseif(fname MATCHES "\\.frag$")
        string(REGEX REPLACE "\\.frag$" ".minified.frag" min_name "${fname}")
    endif()
    list(APPEND SHADER_OUTPUTS "${PLS_SHADERS_OUT}/${min_name}")
endforeach()

set(MINIFY_EXTRA_ARGS)
if(MSVC)
    list(APPEND MINIFY_EXTRA_ARGS "--msvc")
endif()

add_custom_command(
    OUTPUT ${SHADER_OUTPUTS}
    COMMAND "${CMAKE_COMMAND}" -E make_directory "${PLS_SHADERS_OUT}"
    COMMAND "${Python3_EXECUTABLE}" "${SHADER_SRC_DIR}/minify.py"
            -p "${PLY_DIR}"
            -o "${PLS_SHADERS_OUT}"
            ${MINIFY_EXTRA_ARGS}
            ${SHADER_INPUTS}
    DEPENDS ${SHADER_INPUTS} "${SHADER_SRC_DIR}/minify.py"
    COMMENT "Minifying Rive PLS shaders"
    VERBATIM
)

set(SHADER_TARGET_DEPS ${SHADER_OUTPUTS})

if(APPLE)
    set(METAL_OUT_DIR "${PLS_SHADERS_OUT}/macosx")
    set(DRAW_COMB_METAL "${PLS_SHADERS_OUT}/draw_combinations.metal")
    file(GLOB METAL_INPUTS "${SHADER_SRC_DIR}/metal/*.metal")
    set(METAL_AIR_OUTPUTS)

    add_custom_command(
        OUTPUT "${DRAW_COMB_METAL}"
        COMMAND "${CMAKE_COMMAND}" -E make_directory "${METAL_OUT_DIR}"
        COMMAND "${Python3_EXECUTABLE}" "${SHADER_SRC_DIR}/metal/generate_draw_combinations.py" "${DRAW_COMB_METAL}"
        DEPENDS "${SHADER_SRC_DIR}/metal/generate_draw_combinations.py"
        COMMENT "Generating Rive Metal draw combinations"
        VERBATIM
    )

    foreach(mfile IN LISTS METAL_INPUTS)
        get_filename_component(mbase "${mfile}" NAME_WE)
        set(air_out "${METAL_OUT_DIR}/${mbase}.air")
        list(APPEND METAL_AIR_OUTPUTS "${air_out}")
        add_custom_command(
            OUTPUT "${air_out}"
            COMMAND "${CMAKE_COMMAND}" -E make_directory "${METAL_OUT_DIR}"
            COMMAND xcrun -sdk macosx metal
                    -std=macos-metal2.3
                    -mmacosx-version-min=12.0
                    "-I${PLS_SHADERS_OUT}"
                    -ffast-math -ffp-contract=fast -fpreserve-invariance -fvisibility=hidden
                    -c "${mfile}" -o "${air_out}"
            DEPENDS "${mfile}" "${DRAW_COMB_METAL}" ${SHADER_OUTPUTS}
            COMMENT "Compiling Metal shader ${mbase}.metal"
            VERBATIM
        )
    endforeach()

    set(METALLIB_FILE "${METAL_OUT_DIR}/rive_pls_macosx.metallib")
    set(METALLIB_C_FILE "${PLS_SHADERS_OUT}/rive_pls_macosx.metallib.c")

    add_custom_command(
        OUTPUT "${METALLIB_FILE}"
        COMMAND xcrun -sdk macosx metallib ${METAL_AIR_OUTPUTS} -o "${METALLIB_FILE}"
        DEPENDS ${METAL_AIR_OUTPUTS}
        COMMENT "Linking Rive macOS metallib"
        VERBATIM
    )

    add_custom_command(
        OUTPUT "${METALLIB_C_FILE}"
        COMMAND "${Python3_EXECUTABLE}" -c
                "import sys; d=open(sys.argv[1],'rb').read(); open(sys.argv[2],'w').write('unsigned char rive_pls_macosx_metallib[] = {' + ','.join(f'0x{b:02x}' for b in d) + '};\\nunsigned int rive_pls_macosx_metallib_len = ' + str(len(d)) + ';\\n')"
                "${METALLIB_FILE}" "${METALLIB_C_FILE}"
        DEPENDS "${METALLIB_FILE}"
        COMMENT "Embedding Rive macOS metallib as C array"
        VERBATIM
    )

    list(APPEND SHADER_TARGET_DEPS "${METALLIB_C_FILE}")
endif()

add_custom_target(rive_generated_shaders DEPENDS ${SHADER_TARGET_DEPS})

# ---------------------------------------------------------------------------
# 2. HarfBuzz (Rive renamed subset matching dependencies/premake5_harfbuzz_v2.lua)
# ---------------------------------------------------------------------------
set(HB_SOURCES
    "${HARFBUZZ_DIR}/src/hb-aat-layout.cc"
    "${HARFBUZZ_DIR}/src/hb-aat-map.cc"
    "${HARFBUZZ_DIR}/src/hb-blob.cc"
    "${HARFBUZZ_DIR}/src/hb-buffer.cc"
    "${HARFBUZZ_DIR}/src/hb-common.cc"
    "${HARFBUZZ_DIR}/src/hb-draw.cc"
    "${HARFBUZZ_DIR}/src/hb-face-builder.cc"
    "${HARFBUZZ_DIR}/src/hb-face.cc"
    "${HARFBUZZ_DIR}/src/hb-font.cc"
    "${HARFBUZZ_DIR}/src/hb-map.cc"
    "${HARFBUZZ_DIR}/src/hb-number.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-cff1-table.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-cff2-table.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-color.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-face.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-font.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-layout.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-map.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-math.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-meta.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-metrics.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-name.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-arabic.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-default.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-hangul.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-hebrew.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-indic-table.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-indic.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-khmer.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-myanmar.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-syllabic.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-thai.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-use.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shaper-vowel-constraints.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shape-fallback.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shape-normalize.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-shape.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-tag.cc"
    "${HARFBUZZ_DIR}/src/hb-ot-var.cc"
    "${HARFBUZZ_DIR}/src/hb-set.cc"
    "${HARFBUZZ_DIR}/src/hb-shape-plan.cc"
    "${HARFBUZZ_DIR}/src/hb-shape.cc"
    "${HARFBUZZ_DIR}/src/hb-shaper.cc"
    "${HARFBUZZ_DIR}/src/hb-static.cc"
    "${HARFBUZZ_DIR}/src/hb-ucd.cc"
    "${HARFBUZZ_DIR}/src/hb-unicode.cc"
    "${HARFBUZZ_DIR}/src/hb-vector.cc"
    "${HARFBUZZ_DIR}/src/hb-paint.cc"
    "${HARFBUZZ_DIR}/src/hb-paint-bounded.cc"
    "${HARFBUZZ_DIR}/src/hb-paint-extents.cc"
    "${HARFBUZZ_DIR}/src/hb-outline.cc"
    "${HARFBUZZ_DIR}/src/hb-style.cc"
    "${HARFBUZZ_DIR}/src/OT/Var/VARC/VARC.cc"
)
if(APPLE)
    list(APPEND HB_SOURCES
        "${HARFBUZZ_DIR}/src/hb-coretext.cc"
        "${HARFBUZZ_DIR}/src/hb-coretext-shape.cc"
        "${HARFBUZZ_DIR}/src/hb-coretext-font.cc"
    )
endif()

add_library(rive_harfbuzz STATIC ${HB_SOURCES})
target_include_directories(rive_harfbuzz PRIVATE
    "${RIVE_RUNTIME_DIR}/dependencies"
    "${RIVE_RUNTIME_DIR}"
    "${HARFBUZZ_DIR}/src"
)
target_compile_definitions(rive_harfbuzz PRIVATE
    HB_ONLY_ONE_SHAPER
    HAVE_OT
    HB_DISABLE_DEPRECATED
    HB_NO_BUFFER_SERIALIZE
    HB_NO_BUFFER_VERIFY
    HB_NO_BUFFER_MESSAGE
    HB_NO_FALLBACK_SHAPE
    HB_NO_WIN1256
    HB_NO_VERTICAL
    HB_NO_MATH
    HB_NO_BASE
    HB_NO_OT_SHAPE_FRACTIONS
    HB_NO_OT_SHAPE_FALLBACK
    HB_NO_LEGACY
    HB_NO_LAYOUT_COLLECT_GLYPHS
    HB_NO_LAYOUT_RARELY_USED
    HB_NO_LAYOUT_UNUSED
    HB_NO_OT_FONT_GLYPH_NAMES
    HB_NO_HINTING
    HB_NO_NAME
    HB_NO_META
    HB_NO_METRICS
    HB_NO_SVG
    HB_NO_AVAR2
    HB_NO_VAR_HVF
    HB_NO_VAR_COMPOSITES
    HB_NO_EXTERN_HELPERS
    HB_NO_SETLOCALE
    HB_NO_LANGUAGE_LONG
    HB_NO_MMAP
    HB_NO_ATEXIT
    HB_NO_ERRNO
    HB_NO_GETENV
    HB_NO_OPEN
    HB_OPTIMIZE_SIZE
    HB_NO_UCD_UNASSIGNED
)
if(APPLE)
    target_compile_definitions(rive_harfbuzz PRIVATE HAVE_CORETEXT)
endif()
if(MSVC)
    target_compile_options(rive_harfbuzz PRIVATE /W0 /bigobj)
else()
    target_compile_options(rive_harfbuzz PRIVATE -w -Os)
endif()
kittytune_add_force_include(rive_harfbuzz "${RIVE_RUNTIME_DIR}/dependencies/rive_harfbuzz_renames.h")

# ---------------------------------------------------------------------------
# 3. SheenBidi
# ---------------------------------------------------------------------------
add_library(rive_sheenbidi STATIC "${SHEENBIDI_DIR}/Source/SheenBidi.c")
target_include_directories(rive_sheenbidi PRIVATE "${SHEENBIDI_DIR}/Headers")
target_compile_definitions(rive_sheenbidi PRIVATE SB_CONFIG_UNITY)
if(MSVC)
    target_compile_options(rive_sheenbidi PRIVATE /W0)
else()
    target_compile_options(rive_sheenbidi PRIVATE -w -Os)
endif()

# ---------------------------------------------------------------------------
# 4. Yoga (Rive renamed layout engine)
# ---------------------------------------------------------------------------
add_library(rive_yoga STATIC
    "${YOGA_DIR}/yoga/Utils.cpp"
    "${YOGA_DIR}/yoga/YGConfig.cpp"
    "${YOGA_DIR}/yoga/YGLayout.cpp"
    "${YOGA_DIR}/yoga/YGEnums.cpp"
    "${YOGA_DIR}/yoga/YGNodePrint.cpp"
    "${YOGA_DIR}/yoga/YGNode.cpp"
    "${YOGA_DIR}/yoga/YGValue.cpp"
    "${YOGA_DIR}/yoga/YGStyle.cpp"
    "${YOGA_DIR}/yoga/Yoga.cpp"
    "${YOGA_DIR}/yoga/event/event.cpp"
    "${YOGA_DIR}/yoga/log.cpp"
    "${YOGA_DIR}/yoga/YGGridTrackList.cpp"
    "${YOGA_DIR}/yoga/grid/GridLayout.cpp"
)
target_include_directories(rive_yoga PRIVATE
    "${YOGA_DIR}"
    "${RIVE_RUNTIME_DIR}/dependencies"
)
target_compile_definitions(rive_yoga PRIVATE YOGA_EXPORT=)
if(MSVC)
    target_compile_options(rive_yoga PRIVATE /W0)
else()
    target_compile_options(rive_yoga PRIVATE -w)
endif()
kittytune_add_force_include(rive_yoga "${RIVE_RUNTIME_DIR}/dependencies/rive_yoga_renames.h")

# ---------------------------------------------------------------------------
# 5. Rive core runtime
# ---------------------------------------------------------------------------
file(GLOB_RECURSE RIVE_CORE_SOURCES CONFIGURE_DEPENDS "${RIVE_RUNTIME_DIR}/src/*.cpp")
if(APPLE)
    list(APPEND RIVE_CORE_SOURCES "${RIVE_RUNTIME_DIR}/src/text/font_hb_apple.mm")
endif()

add_library(rive STATIC ${RIVE_CORE_SOURCES})
target_include_directories(rive PUBLIC
    "${RIVE_RUNTIME_DIR}/include"
)
target_include_directories(rive PRIVATE
    "${HARFBUZZ_DIR}/src"
    "${SHEENBIDI_DIR}/Headers"
    "${YOGA_DIR}"
    "${RIVE_RUNTIME_DIR}/dependencies"
)
target_compile_definitions(rive PUBLIC
    WITH_RIVE_TEXT
    WITH_RIVE_LAYOUT
    YOGA_EXPORT=
    _RIVE_INTERNAL_
)
if(WIN32)
    target_compile_definitions(rive PUBLIC _USE_MATH_DEFINES)
endif()
if(APPLE)
    set_source_files_properties("${RIVE_RUNTIME_DIR}/src/text/font_hb_apple.mm" PROPERTIES
        COMPILE_OPTIONS "-fobjc-arc"
    )
else()
    target_compile_definitions(rive PRIVATE RIVE_NO_CORETEXT)
endif()
if(MSVC)
    target_compile_options(rive PRIVATE /W0 /bigobj)
else()
    target_compile_options(rive PRIVATE -w)
endif()
kittytune_add_force_include(rive
    "${RIVE_RUNTIME_DIR}/dependencies/rive_harfbuzz_renames.h"
    "${RIVE_RUNTIME_DIR}/dependencies/rive_yoga_renames.h"
)

# ---------------------------------------------------------------------------
# 6. Rive PLS Renderer (OpenGL on Windows/Linux, Metal on macOS)
# ---------------------------------------------------------------------------
file(GLOB PLS_COMMON_SOURCES CONFIGURE_DEPENDS "${RIVE_RUNTIME_DIR}/renderer/src/*.cpp")
list(APPEND PLS_COMMON_SOURCES
    "${RIVE_RUNTIME_DIR}/renderer/src/ore/ore_binding_map.cpp"
    "${RIVE_RUNTIME_DIR}/renderer/src/ore/ore_bind_group_layout.cpp"
)

set(PLS_BACKEND_SOURCES)
if(APPLE)
    list(APPEND PLS_BACKEND_SOURCES
        "${RIVE_RUNTIME_DIR}/renderer/src/metal/background_shader_compiler.mm"
        "${RIVE_RUNTIME_DIR}/renderer/src/metal/render_context_metal_impl.mm"
    )
else()
    list(APPEND PLS_BACKEND_SOURCES
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/gl_state.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/gl_utils.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/load_store_actions_ext.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/render_buffer_gl_impl.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/render_context_gl_impl.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/render_target_gl.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/pls_impl_webgl.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/src/gl/pls_impl_rw_texture.cpp"
        "${RIVE_RUNTIME_DIR}/renderer/glad/src/egl.c"
        "${RIVE_RUNTIME_DIR}/renderer/glad/src/gles2.c"
        "${RIVE_RUNTIME_DIR}/renderer/glad/glad_custom.c"
    )
endif()

add_library(rive_pls_renderer STATIC ${PLS_COMMON_SOURCES} ${PLS_BACKEND_SOURCES})
add_dependencies(rive_pls_renderer rive_generated_shaders)

# Upstream Rive's render_context_impl.hpp forward-declares Texture while returning rcp<Texture>(nullptr) inline;
# GCC eagerly requires Texture's definition in translation units (e.g. pls_impl_webgl.cpp) that don't include texture.hpp.
set(_pls_cxx_sources)
foreach(_src IN LISTS PLS_COMMON_SOURCES PLS_BACKEND_SOURCES)
    get_filename_component(_ext "${_src}" EXT)
    if(NOT _ext STREQUAL ".c")
        list(APPEND _pls_cxx_sources "${_src}")
    endif()
endforeach()
if(MSVC)
    set_property(SOURCE ${_pls_cxx_sources} APPEND PROPERTY COMPILE_OPTIONS
        "/FI${RIVE_RUNTIME_DIR}/renderer/include/rive/renderer/texture.hpp"
    )
else()
    set_property(SOURCE ${_pls_cxx_sources} APPEND PROPERTY COMPILE_OPTIONS
        "-include"
        "${RIVE_RUNTIME_DIR}/renderer/include/rive/renderer/texture.hpp"
    )
endif()
target_include_directories(rive_pls_renderer PUBLIC
    "${RIVE_RUNTIME_DIR}/renderer/include"
    "${RIVE_RUNTIME_DIR}/include"
    "${RIVE_RUNTIME_DIR}/decoders/include"
    "${PLS_GEN_ROOT}"
)
target_include_directories(rive_pls_renderer PRIVATE
    "${RIVE_RUNTIME_DIR}/renderer/src"
)
if(NOT APPLE)
    target_include_directories(rive_pls_renderer PUBLIC
        "${RIVE_RUNTIME_DIR}/renderer/glad"
        "${RIVE_RUNTIME_DIR}/renderer/glad/include"
    )
    target_compile_definitions(rive_pls_renderer PUBLIC RIVE_DESKTOP_GL)
endif()
if(APPLE)
    set_source_files_properties(${PLS_BACKEND_SOURCES} PROPERTIES
        COMPILE_OPTIONS "-fobjc-arc"
    )
endif()
if(MSVC)
    target_compile_options(rive_pls_renderer PRIVATE /W0 /bigobj)
else()
    target_compile_options(rive_pls_renderer PRIVATE -w)
    if(NOT WIN32)
        target_compile_options(rive_pls_renderer PRIVATE
            $<$<COMPILE_LANGUAGE:CXX>:-ffp-contract=on -fassociative-math -Wno-psabi>
        )
    endif()
endif()

# ---------------------------------------------------------------------------
# 7. KittyTune Rive JNI shared library
# ---------------------------------------------------------------------------
set(KITTYTUNE_RIVE_SOURCES
    "${CMAKE_CURRENT_SOURCE_DIR}/KittyTuneRiveJNI.cpp"
)
if(APPLE)
    list(APPEND KITTYTUNE_RIVE_SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/KittyTuneRiveMetal.mm")
endif()

add_library(kittytune_rive SHARED ${KITTYTUNE_RIVE_SOURCES})
set_target_properties(kittytune_rive PROPERTIES
    PREFIX "lib"
    OUTPUT_NAME "kittytune_rive"
)
if(APPLE)
    set_source_files_properties("${CMAKE_CURRENT_SOURCE_DIR}/KittyTuneRiveMetal.mm" PROPERTIES
        COMPILE_OPTIONS "-fobjc-arc"
    )
endif()

target_include_directories(kittytune_rive PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
    "${STB_DIR}"
    ${JNI_INCLUDE_DIRS}
)

target_link_libraries(kittytune_rive PRIVATE
    rive_pls_renderer
    rive
    rive_harfbuzz
    rive_sheenbidi
    rive_yoga
)

if(WIN32)
    if(MINGW)
        target_link_options(kittytune_rive PRIVATE -static -static-libgcc -static-libstdc++)
    endif()
elseif(APPLE)
    target_link_libraries(kittytune_rive PRIVATE
        "-framework Metal"
        "-framework QuartzCore"
        "-framework Foundation"
        "-framework CoreFoundation"
        "-framework CoreText"
        "-framework CoreGraphics"
        objc
    )
else()
    target_link_libraries(kittytune_rive PRIVATE dl pthread)
endif()
