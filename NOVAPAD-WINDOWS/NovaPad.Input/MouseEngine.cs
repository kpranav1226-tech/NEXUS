using System;
using System.Runtime.InteropServices;

namespace NovaPad.Input
{
    public class MouseEngine
    {
        private bool _leftPressed;
        private bool _rightPressed;
        private bool _middlePressed;

        public void Move(int deltaX, int deltaY)
        {
            if (deltaX == 0 && deltaY == 0) return;

            var input = new NativeMethods.INPUT
            {
                type = NativeMethods.INPUT_MOUSE,
                u = new NativeMethods.InputUnion
                {
                    mi = new NativeMethods.MOUSEINPUT
                    {
                        dx = deltaX,
                        dy = deltaY,
                        dwFlags = NativeMethods.MOUSEEVENTF_MOVE
                    }
                }
            };
            NativeMethods.SendInput(1, new[] { input }, Marshal.SizeOf(typeof(NativeMethods.INPUT)));
        }

        public void SetLeftButton(bool pressed)
        {
            if (_leftPressed == pressed) return;
            _leftPressed = pressed;
            SendMouseButton(pressed ? NativeMethods.MOUSEEVENTF_LEFTDOWN : NativeMethods.MOUSEEVENTF_LEFTUP);
        }

        public void SetRightButton(bool pressed)
        {
            if (_rightPressed == pressed) return;
            _rightPressed = pressed;
            SendMouseButton(pressed ? NativeMethods.MOUSEEVENTF_RIGHTDOWN : NativeMethods.MOUSEEVENTF_RIGHTUP);
        }

        public void SetMiddleButton(bool pressed)
        {
            if (_middlePressed == pressed) return;
            _middlePressed = pressed;
            SendMouseButton(pressed ? NativeMethods.MOUSEEVENTF_MIDDLEDOWN : NativeMethods.MOUSEEVENTF_MIDDLEUP);
        }

        public void Scroll(int delta)
        {
            if (delta == 0) return;
            var input = new NativeMethods.INPUT
            {
                type = NativeMethods.INPUT_MOUSE,
                u = new NativeMethods.InputUnion
                {
                    mi = new NativeMethods.MOUSEINPUT
                    {
                        mouseData = (uint)(delta * 120),
                        dwFlags = NativeMethods.MOUSEEVENTF_WHEEL
                    }
                }
            };
            NativeMethods.SendInput(1, new[] { input }, Marshal.SizeOf(typeof(NativeMethods.INPUT)));
        }

        public void ReleaseAllButtons()
        {
            if (_leftPressed) SetLeftButton(false);
            if (_rightPressed) SetRightButton(false);
            if (_middlePressed) SetMiddleButton(false);
        }

        private static void SendMouseButton(uint flag)
        {
            var input = new NativeMethods.INPUT
            {
                type = NativeMethods.INPUT_MOUSE,
                u = new NativeMethods.InputUnion
                {
                    mi = new NativeMethods.MOUSEINPUT
                    {
                        dwFlags = flag
                    }
                }
            };
            NativeMethods.SendInput(1, new[] { input }, Marshal.SizeOf(typeof(NativeMethods.INPUT)));
        }
    }
}
