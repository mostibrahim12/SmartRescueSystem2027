#!/bin/sh
# Compile and start SmartRescue 2027 (run from the project folder)
cd "$(dirname "$0")"
mkdir -p out
javac -d out src/*.java && java -cp out MainGUI
