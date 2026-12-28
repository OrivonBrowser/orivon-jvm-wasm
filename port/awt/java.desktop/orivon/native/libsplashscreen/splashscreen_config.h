/*
 * Splash screen for a web page: the types splashscreen_impl.h needs from a platform. Licensed like OpenJDK,
 * under the GNU General Public License version 2 with the "Classpath" exception.
 */
#ifndef SPLASHSCREEN_CONFIG_H
#define SPLASHSCREEN_CONFIG_H

#include <inttypes.h>
#include <pthread.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>
#include <unistd.h>

typedef uint32_t rgbquad_t;
typedef uint16_t word_t;
typedef uint8_t byte_t;
typedef struct {
    short x, y;
    unsigned short width, height;
} RECT_T;

#define RECT_EQ_X(r1,r2)        ((r1).x==(r2).x && (r1).width==(r2).width)
#define RECT_SET(r,xx,yy,ww,hh) (r).x=(xx), (r).y=(yy); (r).width=(ww); \
                                      (r).height=(hh);
#define RECT_INC_HEIGHT(r)      (r).height++;

#define INLINE static

#endif
