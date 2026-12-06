using System;
using NovaPad.Protocol;
using NovaPad.Protocol.Packets;

namespace NovaPad.Input
{
    public class InputMapper
    {
        private readonly KeyboardEngine _keyboard;
        private readonly MouseEngine _mouse;

        // Virtual-Key codes
        private const ushort VK_W = 0x57;
        private const ushort VK_A = 0x41;
        private const ushort VK_S = 0x53;
        private const ushort VK_D = 0x44;
        private const ushort VK_SPACE = 0x20;
        private const ushort VK_SHIFT = 0x10;
        private const ushort VK_CONTROL = 0x11;
        private const ushort VK_E = 0x45;
        private const ushort VK_R = 0x52;
        private const ushort VK_TAB = 0x09;
        private const ushort VK_ESCAPE = 0x1B;
        private const ushort VK_UP = 0x26;
        private const ushort VK_DOWN = 0x28;
        private const ushort VK_LEFT = 0x25;
        private const ushort VK_RIGHT = 0x27;

        public InputMapper(KeyboardEngine keyboard, MouseEngine mouse)
        {
            _keyboard = keyboard;
            _mouse = mouse;
        }

        public void ProcessInput(InputStatePacket packet)
        {
            switch (packet.Mode)
            {
                case ControllerMode.KeyboardMouse:
                    ProcessKeyboardMouse(packet);
                    break;
                case ControllerMode.Racing:
                    ProcessRacing(packet);
                    break;
                case ControllerMode.Gamepad:
                case ControllerMode.Custom:
                default:
                    ProcessGamepad(packet);
                    break;
            }
        }

        private void ProcessKeyboardMouse(InputStatePacket p)
        {
            // WASD mapping
            UpdateKey(VK_W, p.ButtonA);
            UpdateKey(VK_A, p.ButtonB);
            UpdateKey(VK_S, p.ButtonX);
            UpdateKey(VK_D, p.ButtonY);

            // Modifiers & Actions
            UpdateKey(VK_SPACE, p.ButtonStart);
            UpdateKey(VK_SHIFT, p.ButtonR1);
            UpdateKey(VK_CONTROL, p.ButtonL1);
            UpdateKey(VK_E, p.ButtonSelect);
            UpdateKey(VK_R, p.DPadUp);
            UpdateKey(VK_TAB, p.DPadRight);
            UpdateKey(VK_ESCAPE, p.DPadLeft);

            // Mouse
            _mouse.Move(p.MouseDeltaX, p.MouseDeltaY);
            _mouse.SetLeftButton((p.MouseButtons & 0x01) != 0);
            _mouse.SetRightButton((p.MouseButtons & 0x02) != 0);
            _mouse.SetMiddleButton((p.MouseButtons & 0x04) != 0);
            if (p.ScrollDelta != 0) _mouse.Scroll(p.ScrollDelta);
        }

        private void ProcessRacing(InputStatePacket p)
        {
            // Gyroscope steering mapped to keyboard arrows / A & D
            if (p.GyroX > 5000)
            {
                _keyboard.SendKeyDown(VK_RIGHT);
                _keyboard.SendKeyUp(VK_LEFT);
            }
            else if (p.GyroX < -5000)
            {
                _keyboard.SendKeyDown(VK_LEFT);
                _keyboard.SendKeyUp(VK_RIGHT);
            }
            else
            {
                _keyboard.SendKeyUp(VK_LEFT);
                _keyboard.SendKeyUp(VK_RIGHT);
            }

            // Throttle & Brake
            UpdateKey(VK_UP, p.RightTrigger > 50 || p.ButtonA);
            UpdateKey(VK_DOWN, p.LeftTrigger > 50 || p.ButtonX);
            UpdateKey(VK_SPACE, p.ButtonX); // Handbrake
        }

        private void ProcessGamepad(InputStatePacket p)
        {
            // D-Pad to arrow keys
            UpdateKey(VK_UP, p.DPadUp);
            UpdateKey(VK_DOWN, p.DPadDown);
            UpdateKey(VK_LEFT, p.DPadLeft);
            UpdateKey(VK_RIGHT, p.DPadRight);

            // Face buttons to gaming keys
            UpdateKey(VK_SPACE, p.ButtonA);
            UpdateKey(VK_E, p.ButtonX);
            UpdateKey(VK_R, p.ButtonY);
            UpdateKey(VK_ESCAPE, p.ButtonSelect);
            UpdateKey(VK_TAB, p.ButtonStart);

            // Analog stick to WASD
            if (p.LeftStickY > 10000) _keyboard.SendKeyDown(VK_W); else _keyboard.SendKeyUp(VK_W);
            if (p.LeftStickY < -10000) _keyboard.SendKeyDown(VK_S); else _keyboard.SendKeyUp(VK_S);
            if (p.LeftStickX < -10000) _keyboard.SendKeyDown(VK_A); else _keyboard.SendKeyUp(VK_A);
            if (p.LeftStickX > 10000) _keyboard.SendKeyDown(VK_D); else _keyboard.SendKeyUp(VK_D);
        }

        private void UpdateKey(ushort vk, bool pressed)
        {
            if (pressed) _keyboard.SendKeyDown(vk);
            else _keyboard.SendKeyUp(vk);
        }

        public void EmergencyReleaseAll()
        {
            _keyboard.ReleaseAllKeys();
            _mouse.ReleaseAllButtons();
        }
    }
}
