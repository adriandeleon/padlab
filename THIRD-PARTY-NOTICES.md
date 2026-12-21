# Third-party notices

PadLab itself is MIT-licensed (see LICENSE). It is built on the following software.

## SDL 3 — zlib License

Linked into native builds on Linux; loaded as a shared library otherwise.
https://www.libsdl.org

```
Copyright (C) 1997-2026 Sam Lantinga <slouken@libsdl.org>

This software is provided 'as-is', without any express or implied
warranty.  In no event will the authors be held liable for any damages
arising from the use of this software.

Permission is granted to anyone to use this software for any purpose,
including commercial applications, and to alter it and redistribute it
freely, subject to the following restrictions:

1. The origin of this software must not be misrepresented; you must not
   claim that you wrote the original software. If you use this software
   in a product, an acknowledgment in the product documentation would be
   appreciated but is not required.
2. Altered source versions must be plainly marked as such, and must not be
   misrepresented as being the original software.
3. This notice may not be removed or altered from any source distribution.
```

### HIDAPI (part of SDL) — original HIDAPI license

```
HIDAPI - Multi-Platform library for communication with HID devices.

Copyright 2009, Alan Ott, Signal 11 Software.
All Rights Reserved.

This software may be used by anyone for any reason so
long as the copyright notice in the source files
remains intact.
```

## AtlantaFX — MIT License

https://github.com/mkpaz/atlantafx

```
Copyright (c) 2022 mkpaz

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## OpenJFX (JavaFX) — GPL v2 with the Classpath Exception

https://openjfx.io · License: https://openjdk.org/legal/gplv2+ce.html

## StaticFX (native builds only) — GPL v2 with the Classpath Exception

The JavaFX static libraries and GraalVM feature used to build the native executable.
https://github.com/HebiRobotics/staticfx · License: https://openjdk.org/legal/gplv2+ce.html

## Java runtime

- JVM builds run on the Java runtime you installed (for example Eclipse Temurin,
  GPL v2 with the Classpath Exception).
- Native builds made with Oracle GraalVM contain GraalVM's runtime, licensed under
  the GraalVM Free Terms and Conditions (GFTC):
  https://www.oracle.com/downloads/licenses/graal-free-license.html
  Builds made with GraalVM Community Edition use GPL v2 with the Classpath Exception instead.
