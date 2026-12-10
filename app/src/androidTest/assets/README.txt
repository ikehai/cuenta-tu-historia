synthetic.mp4: 2 seconds of generated testsrc2 color patterns with a 440 Hz sine wave.
No camera, microphone, photographs, speech, or personal data were used.
Recreate with:
ffmpeg -f lavfi -i testsrc2=size=640x360:rate=30 -f lavfi -i sine=frequency=440:sample_rate=44100 -t 2 -c:v libx264 -profile:v baseline -pix_fmt yuv420p -b:v 1800k -bf 0 -g 30 -c:a aac -b:a 96k -ac 1 -movflags +faststart synthetic.mp4
