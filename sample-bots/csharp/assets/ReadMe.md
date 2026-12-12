# Sample bots for Robocode Tank Royale for C# / .NET

This directory contains sample bots for Robocode Tank Royale developed for C# programming language and .NET platform.

## Requirements for running the sample bots

1. Install the [.NET 8 SDK](https://dotnet.microsoft.com/download/dotnet/8.0). It includes the tools and runtime that `dotnet run` uses to build and launch the sample bots from source.
2. Unpack the archive or copy the bot directories into your `bots` directory.

A compatible newer SDK can build the samples, but the default launch still requires the .NET 8 runtime because the projects target `net8.0`.

## Bot directories

Each bot has its own subdirectory (bot directory) that contains:

* A C-sharp source file (.cs) that provides the program logic of the bot.
* A JSON file (.json) that provides information about the bot.
* A C-sharp project source file (.csproj) used for compiling and running the bot with the `dotnet` command.
* A `NuGet.Config` file for managing NuGet package sources.
* Script files (.cmd and .sh) are optional for starting the bot.

## Running a bot

The bot can be run by Robocode without any script file by using the information in the bot's JSON file.
By default, the booter assumes that the base C# class has the same name as the bot directory.
If the base class has a different name, it must be specified using the `base` property in the JSON file.
However, a script file can still be used for running the bot, which is `dotnet run` for the sample bots for .NET.
The project source file for C# (.csproj) provides the `dotnet` command with information about how to run the bot,
e.g. using the NuGet package for the bot API.
The `dotnet` command will automatically compile the bot and run it afterward as an executable.

You can run a sample bot manually from the command line by going into the bot directory (using the `cd` command) and
writing:

    dotnet run

## Slow boot up the first time

Note that when you run a sample bot for .NET for the first time, it takes some additional time to build before it is
ready to join the battle. Hence, it might take a while before the bot becomes available on the list of Joined Bots on
the GUI. So please be patient.
