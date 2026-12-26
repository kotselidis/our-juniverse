# Our Juniverse

The real solar system, tonight, drawn by Java on the GPU: the Sun, 8 planets, 460 moons, 37,619 stars and 1.6 million asteroids and comets, each one where it is right now.

Fly to any world, look at photos from space missions, and let a narrator tell you about it. Turn time forward or back, from 3000 BC to 3000 AD, or jump to the next solar eclipse.

Then watch the whole life of the Sun in 12 chapters, from a cold cloud to a red giant and a white dwarf, and see what would happen if it were twenty times heavier: a supernova.

Or travel with seven spacecraft, from Voyager to Parker Solar Probe, along the paths they really flew.

![The solar system tonight, with 1.6 million asteroids](media/tonight.jpg)

| | |
|---|---|
| ![Saturn, with its facts and story](media/saturn.jpg) | ![The Earth beside the red giant](media/giant.jpg) |
| ![Voyager 2 over Neptune in 1989](media/voyager.jpg) | ![New Horizons on its way to Pluto in 2015](media/pluto.jpg) |

![A supernova, if the Sun were twenty times heavier](media/supernova.jpg)

## Start

You need Java 25 and a GPU that TornadoVM can use: Apple Silicon, or NVIDIA (not tested yet).

With [JBang](https://www.jbang.dev), without cloning anything:

```bash
jbang juniverse@kotselidis/our-juniverse
```

When it is ready, the terminal says so: open http://localhost:8160. The first start downloads about 10 MB of maps and 300 MB with the orbits of all asteroids, and 164 MB for the narrator's voice. The narrator then prepares all stories, which keeps some CPU cores busy for a few minutes. Everything else works while the asteroids are still on their way. They are kept in `~/.cache/until-the-sun-goes-out`.

JBang fetches JDK 25 if you do not have it, and TornadoVM comes from Maven Central.

In a clone of this repository, `./run.sh` builds with Maven instead, and runs the tests. `PORT` changes the port, `STORE` the folder of the downloads, and `GPU_MEMORY` how much memory the GPU may use at most (4GB).

## What you can do

- **Fly**: click a name or a world. Drag to look around, scroll to come closer. The arrow keys, plus and minus work too.
- **Find**: any planet, moon, asteroid or comet by name or number, such as Titan, Apophis or 433.
- **Grand Tour**: 24 worlds, with a story for each.
- **Time**: stand still, real time, or up to a year in a second, in both directions.
- **Next solar eclipse**: see the shadow of the Moon cross the Earth.
- **The life of the Sun**, and **If it were 20 times heavier**: a told story with 16 chapters. Drag along the line to go to any moment. A diagram shows how hot and how bright the star is.
- **Space missions**: Voyager 1 and 2, Cassini, New Horizons, Rosetta, Juno and Parker Solar Probe, told in 33 chapters. The panel shows how far away the craft is, how fast it flies, and how long a radio signal needs.
- **Music**: made by the program itself. Each planet rings a bell when it has gone around the Sun once.
- **Under the hood**, at the top right: the load of the GPU, the time of each kernel, and what the JVM does, measured while you watch.

## What is real

| | |
|---|---|
| **Measured** | Photos, maps, sizes, masses, stars, and the orbits that JPL publishes. The clouds on the Earth are from two days ago. |
| **Calculated** | Positions, sunlight, shadows and eclipses. The planets are within about 0.2 degrees of JPL Horizons between 2000 and 2030, and eclipses come within minutes of NASA's times. The moons were fitted to Horizons from 1990 to 2049: 406 of 460 are typically within 5 degrees there, and for five small ones the place is only a guess. Long before or after, moons and asteroids drift away from their true places. |
| **The life of the Sun** | Age, width, brightness, heat and mass come from the [MIST](https://mist.science) star models. Planets move outward as the Sun loses weight, and are gone once it has reached them. Other models differ, for example in whether the Earth escapes. |
| **Space missions** | The paths come from JPL Horizons, the 3D models from NASA, at their real size. Close to a planet, a path is kept as seen from there, so heights and times are right. Moons may be off by some degrees, and how a craft was turned is mostly a guess. |
| **Drawn by us** | The cloud, the disk, the nebula, the supernova and the molten Earth, which are likenesses and not simulations. The colors of Saturn, Uranus and Neptune, the fine lines in Saturn's rings, the boiling of the Sun, and worlds without a map, which are plain balls. Far worlds get as much light as near ones. |

The Sun will not explode as a supernova: it is too light. It will become a red giant, and then a white dwarf.

## How it works

- [Lens.java](src/main/java/demo/sun/Lens.java): the GPU kernels, with TornadoVM's `KernelContext`. One solves Kepler's equation for every asteroid in every picture; another draws surfaces, rings, air, shadows and eclipses.
- [Space.java](src/main/java/demo/sun/Space.java): time, camera and the plan for the GPU.
- [Orbit.java](src/main/java/demo/sun/Orbit.java), [Planets.java](src/main/java/demo/sun/Planets.java): where things are.
- [Voice.java](src/main/java/demo/sun/Voice.java): the narrator, Kokoro, a speech network with 82 million parameters, in jinfer on the CPU. The voice is a blend of two of Kokoro's voices, Heart and Nicole. How the stories sound is written down in `speech.txt`, so you need no pronunciation program. After a change of a story, run `scripts/speak.py`.
- [Star.java](src/main/java/demo/sun/Star.java), [Life.java](src/main/java/demo/sun/Life.java): the lives of both stars, and the scenes of the story.
- [Flight.java](src/main/java/demo/sun/Flight.java), [Crafts.java](src/main/java/demo/sun/Crafts.java), [Missions.java](src/main/java/demo/sun/Missions.java): the spacecraft. They are ray traced on the GPU, with shadows.
- [Music.java](src/main/java/demo/sun/Music.java): three minutes of music, added up on the GPU.
- [Engine.java](src/main/java/demo/sun/Engine.java): the measurements for the panel.
- `scripts/`: how the tables in `src/main/resources/data` were made.

## Similar projects

Others do parts of this, some of them better: [NASA's Eyes](https://eyes.nasa.gov/), [Gaia Sky](https://gaiasky.space/) (also in Java), [OpenSpace](https://www.openspaceproject.com/), [Celestia](https://celestiaproject.space/), and for asteroids in the browser [asteroid-viewer](https://github.com/Echo-Off-/asteroid-viewer) and [astorb-webgl](https://github.com/npiegdon/astorb-webgl).

## Credits and references

The **Credits** button in the app lists every data source, mission, map, photo, paper and library, with links. The list is in [credits.json](src/main/resources/data/credits.json), the photos in [photos.json](src/main/resources/data/photos.json) and the maps in [maps.txt](src/main/resources/data/maps.txt).

Data and pictures: NASA, JPL, ESA, USGS Astrogeology, and the teams of the missions. This is an independent demo; none of them made, checked or endorsed it. The narrator is a synthetic voice.
