# Segmentation

An interactive segmenter (like Gallery's Magic touch) cuts out the object a user points at:

```kotlin
mesh.ensure("magic-touch").collect { }
val photo = Part.Image(pngBytes, "image/png")
val mask = mesh.segment("magic-touch", photo, listOf(Point(0.52f, 0.40f)))
println("${mask.width}×${mask.height}, ${mask.coverage * 100}% of the picture")
```

`Point`s are normalized from the top left (0..1 on each axis) and mark the object. Strokes give
more control:

```kotlin
val mask = mesh.segment(
    "magic-touch", photo,
    listOf(
        Stroke(listOf(Point(0.4f, 0.4f), Point(0.6f, 0.45f)), Brush.Positive),   // this
        Stroke(listOf(Point(0.7f, 0.2f), Point(0.75f, 0.3f)), Brush.Negative),   // not this
    ),
)
```

`Brush.Lasso` draws around the object instead. From Java, the strokes overload is
`segmentStrokes`.

The `Mask` is the size of the image: `alpha` holds one byte per pixel, row by row (0 outside,
255 inside, values between at the edges); `coverage` is the share of pixels above one half.

The runtime keeps the last image's encoding: more taps or strokes on the same image answer much
faster than the first.
