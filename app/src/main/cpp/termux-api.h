/*
 * Adapted from termux/termux-api-package (termux-api.h).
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
 */

#ifndef TERMUX_API_H
#define TERMUX_API_H

#include <stdlib.h>

#include <sys/types.h>

#if defined(__cplusplus)
extern "C" {
#endif

_Noreturn void exec_am_broadcast(int, char**, char*, char*);
_Noreturn void exec_am_broadcast_v2(int, char**, pid_t, uid_t, unsigned long long, char*, char*);
_Noreturn void contact_plugin(int, char**, char*, char*);
_Noreturn void contact_plugin_v2(int, char**, pid_t, uid_t, unsigned long long, char*, char*);
unsigned long long get_process_starttime(pid_t pid);
void generate_uuid(char*);
void* transmit_stdin_to_socket(void*);
int transmit_socket_to_stdout(int);
int run_api_command(int, char**);

#if defined(__cplusplus)
}
#endif

#endif /* TERMUX_API_H */
