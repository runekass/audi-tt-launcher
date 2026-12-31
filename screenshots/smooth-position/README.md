# The car glides on the map (fix/smooth-position): recordings, not to be merged

Emulator (1024 x 600), the start page, Blurred glass, a straight drive northbound at 80 km/h with one fix a second.

- `before-80.mp4`: main (the camera eased to a stop before each fix, and Google's dot had its own position).
- `after-80.mp4`: fix/smooth-position (one smooth position, the camera frame by frame, the launcher's own arrow).
- `route-google-marker.mp4`: with a route, the simulator driving; Google moves the car, unchanged.

The screen recorder writes a frame only when the screen changes: before 52 a second with 15 gaps of up to
168 ms in 15 s, after 59 a second with one gap of 50 ms, with a route 60 a second with none over 19 ms.
Not recorded in the car.
