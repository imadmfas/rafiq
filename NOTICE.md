# Notices

BYD Assistant NG is free software under the GNU General Public License, version 3 (see [LICENSE](LICENSE)).

It began as a fork of **Assistant** by KangRio (https://github.com/kangrio/Assistant), which is licensed under the MIT
License, reproduced here as that licence requires:

---

MIT License

Copyright (c) 2026 KangRio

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

---

The live microphone broadcast takes the echo out of the cabin microphone with the mobile echo canceller (AECM) of the open-source
**WebRTC** audio processing code. It is in `app/src/main/cpp/third_party/webrtc_aecm`, unmodified, as released in
`webrtc-audio-processing` 0.3.1 by the PulseAudio project (https://freedesktop.org/software/pulseaudio/webrtc-audio-processing/),
under the BSD 3-Clause licence below and with Google's patent grant (`PATENTS` in that folder):

---

Copyright (c) 2011, Google Inc. All rights reserved.

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions are
met:

  * Redistributions of source code must retain the above copyright
    notice, this list of conditions and the following disclaimer.

  * Redistributions in binary form must reproduce the above copyright
    notice, this list of conditions and the following disclaimer in
    the documentation and/or other materials provided with the
    distribution.

  * Neither the name of Google nor the names of its contributors may
    be used to endorse or promote products derived from this software
    without specific prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
"AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

## Voices of the assistant that works without internet

- Man's voice: Piper `ar_JO-kareem-medium`.
- Woman's voice: `ar_JO-SA_dii-high` (OpenVoiceOS / TigreGotico, https://huggingface.co/OpenVoiceOS/phoonnx_ar-SA_dii_espeak), licensed
  CC BY-NC-SA 4.0 (https://creativecommons.org/licenses/by-nc-sa/4.0/): it may be passed on with this notice, but **not used
  commercially**. Leave `app/src/main/assets/offline/tts-female` out of anything that is sold.

## The phone app

- Reads the car's QR code with [ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded) (Apache-2.0).
- The letter of the icons is drawn from the Cairo typeface (SIL Open Font License 1.1).
- Over the internet, the car and the phone meet at public MQTT relays (broker.emqx.io, broker.hivemq.com). Every message is sealed with the
  car's own key (AES-256-GCM), which only its QR code carries; the relays see neither what is said nor whose car it is.
