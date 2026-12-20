/* termux-api-broadcast.c - helper binary for calling built-in Modern Termux APIs
 * Adapted from termux/termux-api-package (termux-api-broadcast.c).
 * Modified for Modern Termux Advanced (2026-11-24 – 2026-12-16).
 *
 * MIT License
 *
 * Copyright (c) 2017-2021 Termux
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 *
 * Usage: modern-termux-api <ApiMethod> ${ADDITIONAL_FLAGS}
 * This executes
 *   am broadcast --user 0 -n com.termux/com.termux.api.TermuxApiReceiver \
 *   --es socket_input ${OUTPUT_SOCKET} \
 *   --es socket_output ${INPUT_SOCKET} \
 *   --es api_method <ApiMethod> \
 *   ${ADDITIONAL_FLAGS}
 * where ${INPUT_SOCKET} and ${OUTPUT_SOCKET} are addresses to linux
 * abstract namespace sockets, used to pass on stdin to the java
 * implementation and pass back output from java to stdout.
 */

#include "termux-api.h"

int main(int argc, char** argv) {
    /* Run the api command */
    run_api_command(argc, argv);

    return 0;
}
