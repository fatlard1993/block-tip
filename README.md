# Block Tip

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/block-tip"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Look at anything and a small card at the top of the screen gives you its picture, its name, and the one thing about it that looking cannot tell you.

![A field of wheat: the card names it and its growth is a green edge along the bottom](screenshots/crop-card.jpg)
![A cow called Buttercup: what it follows, what it can be milked for, and how it is doing](screenshots/creature-card.jpg)

Anything within six blocks counts, block or creature. The card sits at the top of the screen, clear of the effect icons and under any boss bar that is up.

The card has two rows at most. The first is the name; the second, when there is anything to say, is one line of facts, as many as fit, least important cut first. Marks at the ends of the name line answer "will this tool do?" and "can mobs spawn here?" at a glance.

## The few things to know

- **Marks at the end of the name say whether what is in your hand will do.** Red means swinging costs you something; yellow and green mean it does not. Nothing appears when anything will.
- **A skull on the block's picture** means mobs can spawn on top of that block.
- **The bottom edge is a gauge**: the block you are mining giving way, a creature's health, a crop's growth.
- **An animal says how long** until it can breed again, or until it is grown, and what it eats only while it is ready to breed. A golden dandelion on its picture means it won't grow.
- **Switch to another item in your hotbar** and the card names it for two seconds.
- **`/blocktip`** flips it on or off, `/blocktip sneak` shows it only while sneaking, and `/blocktip hide` never names the block you are looking at again. Each changes only your own card.

## Learn more

- [What the card says](docs/the-card.md): details worth knowing, what it says about vanilla blocks, animals and the skull, and boss bars.
- [What to hold](docs/what-to-hold.md): every mark at the end of the name line, and what it means.
- [The item you switch to](docs/held-item.md): the held-item card, and how long it lasts.
- [Turning it off, and hiding blocks](docs/commands.md): every `/blocktip` command, and the same choices in the mods menu and the action menus.
- [With other mods](docs/other-mods.md): what each of the suite's mods adds to the card, from a barrel's ageing to a copper line's signal.

## For server owners

### Pandorical

Block Tip runs server-side, and needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical) on the server. The card is a Pandorical HUD, so players need no Block Tip jar, only Pandorical, without which a Java game cannot join.

### Compatibility

Jade and WTHIT name what you are looking at too, so with either installed you would see two labels; its manifest lists them as conflicts, so the loader says so at startup.

### For other mods

Other mods can add to the card through `BlockTipApi`:

- `line`: a fixed line for a block id
- `describe` / `illustrate`: a line, or a line with an item picture (or two with an arrow between: hold this, get that), worked out from the block in front of the player, with an optional priority for where it falls on a shared line
- `describeEntity`: a line for a creature; several mods' lines share the card, as many as fit
- `meterEntity`: a second bar for a creature, drawn over its health: fuel, charge, anything it spends
- `slice`: a line that stays up under the card, whatever the player is looking at, for as long as it has something to say: how far a lead has run, a timer
- `name` / `nameEntity`: replace the card's title
- `icon`: a picture for a block with no item, or a stack drawn with its components for one block in particular, such as a miniature showing its build
- `growth`: a 0-to-1 growth fraction for a plant that has no age property
- `bossBar` / `bossBarCheck`: tell the card a boss bar is up
- `inspection`: let a claim or protection mod stop the card reading inside other players' blocks (the name still shows)
- the `block_tip:stand_in` scoreboard tag, for an entity that is really a block

Signatures, examples and the `breaks` version to declare are in [DEVELOPMENT.md](DEVELOPMENT.md#api-for-other-mods). [Crafter Template](https://github.com/fatlard1993/crafter-template), [Player Trade](https://github.com/fatlard1993/player-trade) and [Hemp Craft](https://github.com/fatlard1993/hemp-craft) are among the mods that use it; [With other mods](docs/other-mods.md) lists them all.

### Development

Installing, building and the map of the source are in [DEVELOPMENT.md](DEVELOPMENT.md).

### License

MIT, see [LICENSE](LICENSE).
