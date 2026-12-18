package main

import (
	"encoding/binary"
	"image"
	"image/png"
	"math"
	"math/rand"
	"os"
	"path/filepath"
)

const (
	width  = 2048
	height = 2048
)

type theme struct {
	name   string
	base   [3]int
	accent [3]int
	seed   int64
}

func main() {
	themes := []theme{
		{name: "hud_cyan.png", base: [3]int{3, 8, 18}, accent: [3]int{0, 170, 230}, seed: 18342},
		{name: "hud_amber.png", base: [3]int{12, 7, 5}, accent: [3]int{245, 139, 34}, seed: 82613},
		{name: "hud_violet.png", base: [3]int{9, 5, 20}, accent: [3]int{145, 90, 255}, seed: 63971},
	}
	outputDir := "app/src/main/res/drawable-nodpi"
	if err := os.MkdirAll(outputDir, 0755); err != nil {
		panic(err)
	}
	for _, current := range themes {
		if err := render(filepath.Join(outputDir, current.name), current); err != nil {
			panic(err)
		}
	}
	soundDir := "app/src/main/res/raw"
	if err := os.MkdirAll(soundDir, 0755); err != nil {
		panic(err)
	}
	sounds := []sound{
		{name: "boot_chime.wav", duration: 2.1, notes: []note{{330, 0}, {494, 0.24}, {659, 0.53}, {988, 0.9}, {659, 1.35}}},
		{name: "success_chime.wav", duration: 0.72, notes: []note{{523, 0}, {659, 0.13}, {784, 0.29}}},
		{name: "error_tone.wav", duration: 0.62, notes: []note{{330, 0}, {247, 0.22}}},
	}
	for _, current := range sounds {
		if err := renderSound(filepath.Join(soundDir, current.name), current); err != nil {
			panic(err)
		}
	}
}

type note struct {
	frequency float64
	start     float64
}

type sound struct {
	name     string
	duration float64
	notes    []note
}

func render(path string, current theme) error {
	picture := image.NewRGBA(image.Rect(0, 0, width, height))
	random := rand.New(rand.NewSource(current.seed))
	cx, cy := float64(width)*0.5, float64(height)*0.51
	for y := 0; y < height; y++ {
		for x := 0; x < width; x++ {
			dx, dy := float64(x)-cx, float64(y)-cy
			radius := math.Hypot(dx, dy)
			vignette := math.Max(0, 1-math.Hypot(dx/1.35, dy/1.15)/float64(width))
			glow := math.Max(0, 1-math.Hypot(dx, dy)/float64(width)*2)

			red := current.base[0] + int(float64(current.accent[0])*glow*0.07)
			green := current.base[1] + int(float64(current.accent[1])*glow*0.07)
			blue := current.base[2] + int(float64(current.accent[2])*glow*0.09)
			if int(radius)%210 < 2 || x%192 < 2 || y%192 < 2 {
				red += int(float64(current.accent[0]) * vignette * 0.12)
				green += int(float64(current.accent[1]) * vignette * 0.12)
				blue += int(float64(current.accent[2]) * vignette * 0.12)
			}
			if y%6 == 0 {
				red += current.accent[0] / 95
				green += current.accent[1] / 95
				blue += current.accent[2] / 95
			}
			noise := random.Intn(16)
			index := y*picture.Stride + x*4
			picture.Pix[index] = clamp(red + noise)
			picture.Pix[index+1] = clamp(green + noise)
			picture.Pix[index+2] = clamp(blue + noise)
			picture.Pix[index+3] = 255
		}
	}

	file, err := os.Create(path)
	if err != nil {
		return err
	}
	defer file.Close()
	encoder := png.Encoder{CompressionLevel: png.BestCompression}
	return encoder.Encode(file, picture)
}

func clamp(value int) uint8 {
	if value < 0 {
		return 0
	}
	if value > 255 {
		return 255
	}
	return uint8(value)
}

func renderSound(path string, current sound) error {
	const sampleRate = 24000
	sampleCount := int(current.duration * sampleRate)
	file, err := os.Create(path)
	if err != nil {
		return err
	}
	defer file.Close()

	writeString := func(value string) error {
		_, writeErr := file.WriteString(value)
		return writeErr
	}
	writeUint32 := func(value uint32) error {
		return binary.Write(file, binary.LittleEndian, value)
	}
	writeUint16 := func(value uint16) error {
		return binary.Write(file, binary.LittleEndian, value)
	}
	if err := writeString("RIFF"); err != nil {
		return err
	}
	if err := writeUint32(uint32(36 + sampleCount*2)); err != nil {
		return err
	}
	if err := writeString("WAVEfmt "); err != nil {
		return err
	}
	if err := writeUint32(16); err != nil {
		return err
	}
	if err := writeUint16(1); err != nil {
		return err
	}
	if err := writeUint16(1); err != nil {
		return err
	}
	if err := writeUint32(sampleRate); err != nil {
		return err
	}
	if err := writeUint32(sampleRate * 2); err != nil {
		return err
	}
	if err := writeUint16(2); err != nil {
		return err
	}
	if err := writeUint16(16); err != nil {
		return err
	}
	if err := writeString("data"); err != nil {
		return err
	}
	if err := writeUint32(uint32(sampleCount * 2)); err != nil {
		return err
	}

	samples := make([]int16, sampleCount)
	for index := range samples {
		time := float64(index) / sampleRate
		value := 0.0
		for _, currentNote := range current.notes {
			elapsed := time - currentNote.start
			if elapsed < 0 || elapsed > 0.48 {
				continue
			}
			envelope := math.Min(elapsed/0.025, math.Exp(-elapsed*5.5))
			value += math.Sin(2*math.Pi*currentNote.frequency*elapsed) * envelope * 0.28
			value += math.Sin(2*math.Pi*currentNote.frequency*2*elapsed) * envelope * 0.035
		}
		samples[index] = int16(math.Max(-1, math.Min(1, value)) * 32767)
	}
	return binary.Write(file, binary.LittleEndian, samples)
}
