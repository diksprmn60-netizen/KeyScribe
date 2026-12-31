# KeyScribe Trackpad

## Scope

The trackpad is an optional input surface inside the KeyScribe keyboard (IME). It does not create a desktop-style pointer, inject mouse events, draw over other apps, or use an Accessibility Service. Normal QWERTY input remains available by switching back to the Keys mode.

## Layout

- The grip at the top of the panel repositions it within a bounded range of the keyboard window.
- Width is configurable from 65% to 100% of the available keyboard width.
- Height is configurable from 140 dp to 280 dp.
- Cursor movement sensitivity is configurable from 0.5x to 2.0x.
- Width and height are persisted in DataStore.

## Gestures

| Gesture | Action |
| --- | --- |
| One-finger drag | Move the caret in the active text editor |
| One-finger tap | Collapse an active selection at its end where the editor supports it |
| Select toggle + one-finger drag | Extend text selection |
| Double-tap then drag | Temporarily extend text selection |
| Two-finger vertical drag | Move caret vertically by editor line |
| Two-finger tap | Open the in-keyboard edit menu |
| Two-finger horizontal swipe | Undo / Redo where the editor supports context actions |

The pad does not promise page scrolling or pinch-to-zoom. An IME's InputConnection exposes text-editing operations, not a universal viewport scroll/zoom API.

## Edit actions

The toolbar and two-finger menu expose Select All, Cut, Copy, Paste, Undo and Redo through the active editor's InputConnection context-menu actions. Availability depends on the target editor; the keyboard must not claim success when an app does not implement an action.

## Platform limits

Android IMEs interact with the currently focused editor through InputConnection. Editors can implement different subsets of selection, cursor, clipboard and context-menu behavior. Some custom editors may ignore or partially support these operations. The feature is intentionally confined to the active editor and keyboard window.
