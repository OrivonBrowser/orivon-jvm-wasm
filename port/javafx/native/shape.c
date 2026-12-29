/*
 * Shaping for JavaFX: which glyphs stand for a text and how wide each is, by the
 * HarfBuzz that AWT's text is shaped with (libfontmanager).
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, with the
 * "Classpath" exception that accompanies OpenJDK.
 */

#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <ft2build.h>
#include FT_FREETYPE_H
#include FT_TRUETYPE_TABLES_H
#include "hb.h"
#include "hb-ot.h"

static hb_blob_t* table_of(hb_face_t* made, hb_tag_t tag, void* from) {
    FT_Face face = from;
    FT_ULong length = 0;
    if (tag == HB_TAG_NONE || FT_Load_Sfnt_Table(face, tag, 0, NULL, &length) != 0 || length == 0) return NULL;
    FT_Byte* bytes = malloc(length);
    if (bytes == NULL) return NULL;
    if (FT_Load_Sfnt_Table(face, tag, 0, bytes, &length) != 0) {
        free(bytes);
        return NULL;
    }
    return hb_blob_create((const char*) bytes, length, HB_MEMORY_MODE_WRITABLE, bytes, free);
}

static void forget(void* object) {
    FT_Face face = object;
    hb_font_destroy(face->generic.data);
    face->generic.data = NULL;
}

/* FreeType's face keeps the font that is made of it, and lets go of it when it is itself closed. */
static hb_font_t* font_of(FT_Face face) {
    if (face->generic.data == NULL) {
        hb_face_t* made = hb_face_create_for_tables(table_of, face, NULL);
        hb_face_set_index(made, face->face_index & 0xffff);
        hb_face_set_upem(made, face->units_per_EM);
        hb_font_t* font = hb_font_create(made);
        hb_face_destroy(made);
        hb_font_set_scale(font, 1 << 16, 1 << 16);
        hb_ot_font_set_funcs(font);
        face->generic.data = font;
        face->generic.finalizer = forget;
    }
    return face->generic.data;
}

/* Where the script changes after `from`. What belongs to none, a space or a mark, stays with the letters before it, or at the start with those after. */
static int script_ends(const uint16_t* text, int from, int length, hb_script_t* script) {
    hb_unicode_funcs_t* unicode = hb_unicode_funcs_get_default();
    *script = HB_SCRIPT_COMMON;
    for (int i = from; i < length; ) {
        hb_codepoint_t c = text[i];
        int units = 1;
        if ((c & 0xfc00) == 0xd800 && i + 1 < length && (text[i + 1] & 0xfc00) == 0xdc00) {
            c = 0x10000 + ((c & 0x3ff) << 10) + (text[i + 1] & 0x3ff);
            units = 2;
        }
        hb_script_t one = hb_unicode_script(unicode, c);
        if (one != HB_SCRIPT_COMMON && one != HB_SCRIPT_INHERITED && one != HB_SCRIPT_UNKNOWN) {
            if (*script == HB_SCRIPT_COMMON) *script = one;
            else if (one != *script) return i;
        }
        i += units;
    }
    return length;
}

/* The caller holds the font's lock. A glyph is three numbers: which, the place in the
   run of its first character, its width in 1/65536 em. They are in the order glyphs stand from left to right. */
JNIEXPORT jintArray JNICALL Java_com_sun_javafx_font_freetype_WasmGlyphLayout_shape(JNIEnv* env, jclass type,
        jlong facePointer, jcharArray text, jint start, jint length, jboolean rightToLeft) {
    FT_Face face = (FT_Face) (intptr_t) facePointer;
    if (face == NULL || !FT_IS_SCALABLE(face)) return NULL;
    jintArray result = NULL;
    jint* told = NULL;
    int count = 0;
    hb_buffer_t* buffer = hb_buffer_create();
    jchar* chars = malloc(length * sizeof(jchar) + 1);
    if (chars == NULL) goto out;
    (*env)->GetCharArrayRegion(env, text, start, length, chars);
    if ((*env)->ExceptionCheck(env)) goto out;
    /* Letters are shaped by the rules of one script at a time: Arabic after Hebrew is in the same run, and its letters join. */
    for (int from = 0, end; from < length; from = end) {
        hb_script_t script;
        end = script_ends(chars, from, length, &script);
        hb_buffer_clear_contents(buffer);
        /* Without what stands around it, as Pango is given it: a letter at the edge joins none of another run. */
        hb_buffer_add_utf16(buffer, chars + from, end - from, 0, end - from);
        hb_buffer_set_direction(buffer, rightToLeft ? HB_DIRECTION_RTL : HB_DIRECTION_LTR);
        hb_buffer_set_script(buffer, script);
        hb_buffer_guess_segment_properties(buffer);
        /* A mark counts as a character of its own, as Pango asks: a caret is told by it. */
        hb_buffer_set_cluster_level(buffer, HB_BUFFER_CLUSTER_LEVEL_MONOTONE_CHARACTERS);
        hb_shape(font_of(face), buffer, NULL, 0);
        unsigned int more = 0;
        const hb_glyph_info_t* infos = hb_buffer_get_glyph_infos(buffer, &more);
        const hb_glyph_position_t* positions = hb_buffer_get_glyph_positions(buffer, &more);
        if (!hb_buffer_allocation_successful(buffer)) goto out;
        jint* larger = realloc(told, 3 * (count + more) * sizeof(jint) + 1);
        if (larger == NULL) goto out;
        told = larger;
        /* From right to left each script stands left of the one before it. */
        jint* at = told + 3 * count;
        if (rightToLeft) {
            memmove(told + 3 * more, told, 3 * count * sizeof(jint));
            at = told;
        }
        for (unsigned int i = 0; i < more; i++) {
            *at++ = (jint) infos[i].codepoint;
            *at++ = from + (jint) infos[i].cluster;
            *at++ = positions[i].x_advance;
        }
        count += more;
    }
    result = (*env)->NewIntArray(env, 3 * count);
    if (result != NULL) (*env)->SetIntArrayRegion(env, result, 0, 3 * count, told);
out:
    free(told);
    free(chars);
    hb_buffer_destroy(buffer);
    return result;
}
