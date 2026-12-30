# Our Juniverse

The real solar system, tonight, drawn by Java on the GPU: the Sun, 8 planets, 460 moons, 37,619 stars and 1.6 million asteroids and comets, each one where it is right now.

Fly to any world, look at photos from space missions, and let a narrator tell you about it. Turn time forward or back, from 3000 BC to 3000 AD, or jump to the next solar eclipse.

**See the sky above your town**, tonight or on any day from the year 1000 to 2999, such as the one when you were born. The narrator tells you what stands there, and a telescope brings the planets close.

Then watch everything from the Big Bang to the end in 14 chapters: the first stars, the cold cloud that became the Sun, the red giant and the white dwarf. And see what would happen if it were twenty times heavier: a supernova.

Or travel with seven spacecraft, from Voyager to Parker Solar Probe, along the paths they really flew.

Land on the Moon with all six Apollo missions, in real time, over the real ground, with the voices from the radio and the photos that the crews took.

**Land on Mars with Perseverance**, in real time: a parachute at 1,500 kilometers per hour, a jetpack, and a rover that comes down on ropes. It flies the path that NASA worked out from its instruments, and you hear mission control.

**Or land it yourself.** Take over the lander of Apollo 11 at the moment when Neil Armstrong did, beside the crater, with as much fuel as he had. For every picture, the GPU flies 32,768 possible landings to the end, and shows on the ground where you can still come down safely.

**Steer it with your hands**, in front of the camera: turn the sky with one, come closer with two, and make a fist to fly on.

And ask the narrator your own questions. A language model on your computer answers from the facts of NASA and JPL, and she speaks the answer.

## Try it in the browser

There is also a web version, with nothing to install: **[open Our Juniverse](https://kotselidis.net/our-juniverse-web/)**. Everything runs on your own computer: the kernels on your graphics card through WebGPU, and the rest of the Java as JavaScript. You need a browser with WebGPU, such as a current Chrome, and about 3 GB of free memory, which most phones do not have. It downloads about 60 MB before all asteroids are there. A few things are different: you cannot ask the narrator questions or steer with your hands, she speaks about the sky above your town with a voice of your own computer, and the orbits of the asteroids are rounded a little.

Its code is in [our-juniverse-web](https://github.com/kotselidis/our-juniverse-web), converted from this repository with [demo-to-go](https://github.com/kotselidis/demo-to-go). To run the original with Java, see [Start](#start).

[**Watch the highlights in 30 seconds**](media/highlights.mp4)

![The solar system tonight, with 1.6 million asteroids](media/tonight.jpg)

| | |
|---|---|
| ![Saturn, with its facts and story](media/saturn.jpg) | ![The Earth beside the red giant](media/giant.jpg) |
| ![Voyager 2 over Neptune in 1989](media/voyager.jpg) | ![New Horizons on its way to Pluto in 2015](media/pluto.jpg) |

![Orion from the side: its stars are not neighbors](media/stars.jpg)

![The sky above Athens on an evening in August 1985, with Jupiter and the Milky Way](media/sky.jpg)

| | |
|---|---|
| ![The Big Bang](media/bang.jpg) | ![The first stars light up](media/firststars.jpg) |

![Two hands made of stars, over Saturn](media/hands.jpg)

![Perseverance comes down on its ropes, two seconds before the touchdown](media/mars.jpg)

![Perseverance on its parachute, twelve kilometers above Mars](media/parachute.jpg)

![Apollo 11, half a minute before the landing](media/landing.jpg)

![Land it yourself: green points are places where a safe landing is still possible, red ones are too steep](media/pilot.jpg)

| | |
|---|---|
| ![Apollo 17 comes down between the mountains](media/valley.jpg) | ![The narrator answers a question](media/question.jpg) |

![A supernova, if the Sun were twenty times heavier](media/supernova.jpg)

## Start

You need Java 25 and a GPU that TornadoVM can use: Apple Silicon, or NVIDIA (not tested yet).

With [JBang](https://www.jbang.dev), without cloning anything:

```bash
jbang juniverse@kotselidis/our-juniverse
```

When it is ready, the terminal says so: open http://localhost:8160. The first start downloads about 10 MB of maps and 300 MB with the orbits of all asteroids, and 164 MB for the narrator's voice. The networks that find your hands are 8 MB, when you use your hands for the first time. The recordings of the landings on the Moon and on Mars, 2 to 16 MB each, are fetched when you first watch one. The narrator then prepares all stories, which keeps some CPU cores busy for a few minutes. Everything else works while the asteroids are still on their way. They are kept in `~/.cache/until-the-sun-goes-out`.

To end it, close the page: a few seconds later the server stops too. Ctrl+C in the terminal works as well, and `KEEP=true` keeps the server running without a page.

JBang fetches JDK 25 if you do not have it, and TornadoVM comes from Maven Central.

In a clone of this repository, `./run.sh` builds with Maven instead, and runs the tests. `PORT` changes the port, `STORE` the folder of the downloads, and `GPU_MEMORY` how much memory the GPU may use at most (20GB, most of it only for a language model).

## Ask the narrator

For answers you need a language model, as a GGUF file on your computer. Everything else works without one. Download one of these:

| Model | Size | First words after | |
|---|---|---|---|
| [**Qwen3 4B**](https://huggingface.co/unsloth/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf) | 2.5 GB | 1 to 3 seconds | Start with this one. Short and careful answers. |
| [Gemma 4 E2B](https://huggingface.co/unsloth/gemma-4-E2B-it-GGUF/resolve/main/gemma-4-E2B-it-Q8_0.gguf) | 5 GB | 1 to 2 seconds | The quickest, and it tells a little more. |
| [Llama 3.2 3B](https://huggingface.co/mukel/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_0.gguf) | 1.8 GB | 1 to 2 seconds | The smallest download, with very short answers. |
| [Qwen4 35B](https://huggingface.co/unsloth/Qwen4-35B-A3B-GGUF/tree/main/UD-IQ4_XS) | 32 GB | 10 to 20 seconds | The best storyteller. Needs 48 GB of memory. Two files: keep them in one folder. |

Measured on an Apple M4 Pro with 48 GB. Smaller models are not a good idea: Qwen3 0.6B said that the Sun will explode.

Then click **Choose a model** in the page. It lists the models in your downloads and in the folders of LM Studio, Hugging Face and jitLLM, and you can look in any other folder. You can change the model there at any time. If a model cannot run, the page says why. Or give the path at the start:

```bash
MODEL=~/Downloads/Qwen3-4B-Q4_K_M.gguf jbang juniverse@kotselidis/our-juniverse
```

Things to ask:

- Which moon has volcanoes? And how big is it?
- If I weigh 30 kg on Earth, how much is it on Mars?
- How far away is Voyager 1 now?
- What went wrong with Apollo 12?
- Will the Sun explode?

Below each answer you see which facts the model was given. It can still make mistakes.

## What you can do

- **Fly**: click a name or a world. Drag to look around, scroll to come closer. The arrow keys, plus and minus work too.
- **Use hands**: hold a hand up in front of your camera, about an arm away. Move it to look around, and move two apart to come closer. A fist flies on: to the next world, the next planet above your town, or the next chapter. In *Land it yourself* the hands only move the view. The pictures of the camera go to the demo on your own computer and nowhere else, and none is kept.
- **Find**: any planet, moon, asteroid or comet by name or number, such as Titan, Apophis or 433.
- **Grand Tour**: 24 worlds, with a story for each.
- **Time**: stand still, real time, or up to a year in a second, in both directions.
- **Next eclipse**: see the shadow of the Moon cross the Earth.
- **My sky**: pick one of 571 towns, a day and a time. You see the stars, the constellations and the planets as they stood there, and hear what is up. Click a planet to look at it through the telescope. By day, **Daylight** switches the blue sky on and off. Try Luxor on 2 August 2027 at 13:02, when the Moon covers the Sun. Your town and your date stay on your computer.
- **Among the stars**: leave the solar system and fly to Sirius, Vega or Betelgeuse, between 34,161 real stars at their measured distances. Look at the Big Dipper from home, then drag, and it falls apart, because its stars are not neighbors. The slider shows the sky up to 100,000 years ago or from now.
- **From the Big Bang**, and **A heavier Sun**: a told story with 18 chapters. Drag along the line to go to any moment. A diagram shows how hot and how bright the star is.
- **The Moon landings**: Apollo 11, 12, 14, 15, 16 and 17, each in five chapters. The last minutes run in real time with the radio, and the panel shows the height, the speed and the way still to go.
- **Land it yourself**: the arrow keys lean the lander, **W** and **S** change how fast it comes down, and **C** lets the computer fly. There are buttons for it on a touch screen. In the end you see how you did against Armstrong. Too easy? Try it with fuel for only 60 seconds.
- **Ask the narrator**: type a question about the solar system.
- **Perseverance**: its way to Mars and its landing on 18 February 2021, in five chapters. The last three minutes run in real time, with the voices of mission control. They heard everything 11 minutes later, because the radio signal took that long; here you see and hear it together.
- **Space missions**: Voyager 1 and 2, Cassini, New Horizons, Rosetta, Juno and Parker Solar Probe, told in 33 chapters. The panel shows how far away the craft is, how fast it flies, and how long a radio signal needs.
- **Music**: made by the program itself. Each planet rings a bell when it has gone around the Sun once.
- **Under the hood**, at the top right: the load of the GPU, the time of each kernel, and what the JVM does, measured while you watch.

## What is real

| | |
|---|---|
| **Measured** | Photos, maps, sizes, masses, stars, and the orbits that JPL publishes. The clouds on the Earth are from two days ago. |
| **Calculated** | Positions, sunlight, shadows and eclipses. The planets are within about 0.2 degrees of JPL Horizons between 2000 and 2030, and eclipses come within minutes of NASA's times. The moons were fitted to Horizons from 1990 to 2049: 406 of 460 are typically within 5 degrees there, and for five small ones the place is only a guess. Long before or after, moons and asteroids drift away from their true places. |
| **The life of the Sun** | Age, width, brightness, heat and mass come from the [MIST](https://mist.science) star models. Planets move outward as the Sun loses weight, and are gone once it has reached them. Other models differ, for example in whether the Earth escapes. |
| **My sky** | Stars, planets, the Sun and the Moon stand where they did. Nine places between 1931 and 2027 were compared with JPL Horizons, and all are within 0.06 degrees. The times are those of the clocks in that town, as far as the time zone database knows them. Left out: the bending of light by the air, which lifts things at the horizon by half a degree, and the weather. The hills are invented. The lines of the constellations are drawn by us, and other books draw them differently. |
| **Among the stars** | The distances and the motions are those that ESA's satellite Hipparcos measured. Far stars are less certain: Betelgeuse may be a hundred light-years closer or farther. Stars whose distance is only a guess are left out, except bright ones that belong to a constellation, and so are faint ones, so space is much fuller than it looks here. Each star flies straight on, and only sideways, because Hipparcos did not measure how fast stars come closer or move away. So the stars closest to us are less exact in the far past and future. The Milky Way behind them is a picture and stays as we see it from home. From far away all stars are drawn brighter, as with a camera that takes longer. |
| **Space missions** | The paths come from JPL Horizons, the 3D models from NASA, at their real size. Close to a planet, a path is kept as seen from there, so heights and times are right. Moons may be off by some degrees, and how a craft was turned is mostly a guess. |
| **The Moon landings** | The ground comes from the Lunar Reconnaissance Orbiter: half a meter for each point beside the lander, coarser farther away. The Sun stands as high as it did, within 0.2 degrees. Heights are those that the crews read out, with a smooth curve between them. The way to go, how the lander leaned, the dust and the smallest craters are put together by us. Some photos from orbit were taken in the afternoon, so their light was turned around. In the bright day of the Moon, nobody could have seen the stars. |
| **Perseverance** | The path and how the craft leaned come from the reconstruction by the landing team at JPL, every half second. The ground comes from the Mars Reconnaissance Orbiter: 25 centimeters for each point of the picture beside the rover, coarser farther away. The rover is NASA's 3D model. The capsule, the parachute, the jetpack and the ropes were built for this demo from their published sizes; the pattern of the parachute is the real one, with its hidden message. How the heat shield, the parachute and the jetpack flew away was not published, so that is made up, as are the small stones, the dust, the color of the light and the haze. |
| **Land it yourself** | The ground, the crater, and the place, height and speed at the beginning are those of the real landing. How fast the legs may touch the ground, and how steep it may be, comes from NASA's report about them. There is as much fuel as leaves 45 seconds for somebody who flies like Armstrong, as he had. The lander itself is simple: it leans at most about 21 degrees, and its computer keeps the speed that you ask for. How it breaks or falls over is only drawn, and not calculated. A green point means that our computer pilot gets there safely, so a better pilot may find more. |
| **Answers** | Written by a language model from the facts in this program, and nothing from the internet. |
| **The Big Bang** | A likeness, and not a simulation. The times and the order of what happens are those that science knows. Nobody could have watched it from outside, because it happened everywhere. |
| **Drawn by us** | The cloud, the disk, the nebula, the supernova and the molten Earth, which are likenesses and not simulations. The colors of Saturn, Uranus and Neptune, the fine lines in Saturn's rings, the boiling of the Sun, and worlds without a map, which are plain balls. Far worlds get as much light as near ones. |

The Sun will not explode as a supernova: it is too light. It will become a red giant, and then a white dwarf.

## How it works

- [Lens.java](src/main/java/demo/sun/Lens.java): the GPU kernels, with TornadoVM's `KernelContext`. One solves Kepler's equation for every asteroid in every picture; another draws surfaces, rings, air, shadows and eclipses.
- [Space.java](src/main/java/demo/sun/Space.java): time, camera and the plan for the GPU.
- [Orbit.java](src/main/java/demo/sun/Orbit.java), [Planets.java](src/main/java/demo/sun/Planets.java): where things are.
- [Voice.java](src/main/java/demo/sun/Voice.java): the narrator, Kokoro, a speech network with 82 million parameters, in jinfer on the CPU. The voice is a blend of two of Kokoro's voices, Heart and Nicole. How the stories sound is written down in `speech.txt`, so you need no pronunciation program. After a change of a story, run `scripts/speak.py`.
- [Star.java](src/main/java/demo/sun/Star.java), [Life.java](src/main/java/demo/sun/Life.java): the lives of both stars, and the scenes of the story.
- [Bang.java](src/main/java/demo/sun/Bang.java): the Big Bang, two million points of light on the GPU.
- [Sky.java](src/main/java/demo/sun/Sky.java): the sky above a town. The towns and the constellations were made with `scripts/sky.py`.
- [Deep.java](src/main/java/demo/sun/Deep.java): the stars in space. The GPU moves each star to its place at that time and draws it as seen from the camera, in every picture. The stars were prepared with `scripts/deep.py`.
- [Flight.java](src/main/java/demo/sun/Flight.java), [Crafts.java](src/main/java/demo/sun/Crafts.java), [Missions.java](src/main/java/demo/sun/Missions.java): the spacecraft. They are ray traced on the GPU, with shadows.
- [Landing.java](src/main/java/demo/sun/Landing.java), [Sites.java](src/main/java/demo/sun/Sites.java): how the landers came down, and the ground below them. The GPU follows a ray for every pixel over the measured hills, and another one to the Sun for the shadows.
- [Descent.java](src/main/java/demo/sun/Descent.java): how Perseverance came down on Mars, and where each of its parts was. The path and the models were made with `scripts/descent.py`, the ground with `scripts/jezero.py`.
- [Futures.java](src/main/java/demo/sun/Futures.java), [Pilot.java](src/main/java/demo/sun/Pilot.java): the 32,768 landings on the GPU, and yours. Both follow the same rules, and a test checks that they come to the same end.
- [Guide.java](src/main/java/demo/sun/Guide.java), [Facts.java](src/main/java/demo/sun/Facts.java): the answers. The facts that fit best go to the model, which runs on the GPU with jitLLM. [Sounds.java](src/main/java/demo/sun/Sounds.java) turns the answer into sounds for the voice.
- [Hands.java](src/main/java/demo/sun/Hands.java) finds hands in a picture, with two networks in jitNN on the GPU, and [Grasp.java](src/main/java/demo/sun/Grasp.java) says what they want.
- [Music.java](src/main/java/demo/sun/Music.java): three minutes of music, added up on the GPU.
- [Engine.java](src/main/java/demo/sun/Engine.java): the measurements for the panel.
- `scripts/`: how the tables in `src/main/resources/data` were made.

## Similar projects

Others do parts of this, some of them better: [NASA's Eyes](https://eyes.nasa.gov/), [Gaia Sky](https://gaiasky.space/) (also in Java), [OpenSpace](https://www.openspaceproject.com/), [Celestia](https://celestiaproject.space/), and for asteroids in the browser [asteroid-viewer](https://github.com/Echo-Off-/asteroid-viewer) and [astorb-webgl](https://github.com/npiegdon/astorb-webgl).

## Credits and references

The **Credits** button in the app lists every data source, mission, map, photo, paper and library, with links. The list is in [credits.json](src/main/resources/data/credits.json), the photos in [photos.json](src/main/resources/data/photos.json) and the maps in [maps.txt](src/main/resources/data/maps.txt).

Data and pictures: NASA, JPL, ESA, USGS Astrogeology, and the teams of the missions. This is an independent demo; none of them made, checked or endorsed it. The narrator is a synthetic voice.
