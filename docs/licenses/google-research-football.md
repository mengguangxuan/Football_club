# Google Research Football

Copyright 2019 Google LLC & Bastiaan Konings. Licensed under the [Apache License, Version 2.0](Apache-2.0.txt).

The current match engine runs Google Research Football directly. The former Scala engine adapted the following upstream logic in commit `a66fa00`.

- Score and time adjustments, and ball-relative formation positioning, from [teamAIcontroller.cpp](https://github.com/google-research/football/blob/master/third_party/gfootball_engine/src/onthepitch/teamAIcontroller.cpp).
- Receiver projection and interception risk from [elizacontroller.cpp](https://github.com/google-research/football/blob/master/third_party/gfootball_engine/src/onthepitch/player/controller/elizacontroller.cpp).
- Attraction and repulsion for off-ball support and dribbling from [AIfunctions.cpp](https://github.com/google-research/football/blob/master/third_party/gfootball_engine/src/onthepitch/AIsupport/AIfunctions.cpp).
