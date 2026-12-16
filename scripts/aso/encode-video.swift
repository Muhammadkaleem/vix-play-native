// Encodes raw BGRA frames read from stdin into an H.264 MP4 with AVFoundation, so the promo-video
// script (make-promo-videos.py) needs no ffmpeg.
//
// Usage: swift encode-video.swift WIDTH HEIGHT FPS OUT.mp4  < frames.bgra
// Each frame is WIDTH*HEIGHT*4 bytes (B, G, R, A), top row first.
import AVFoundation
import Foundation

let args = CommandLine.arguments
guard args.count == 5, let width = Int(args[1]), let height = Int(args[2]), let fps = Int32(args[3]) else {
    FileHandle.standardError.write("usage: encode-video.swift WIDTH HEIGHT FPS OUT.mp4\n".data(using: .utf8)!)
    exit(2)
}
let outURL = URL(fileURLWithPath: args[4])
try? FileManager.default.removeItem(at: outURL)

let writer = try AVAssetWriter(outputURL: outURL, fileType: .mp4)
let settings: [String: Any] = [
    AVVideoCodecKey: AVVideoCodecType.h264,
    AVVideoWidthKey: width,
    AVVideoHeightKey: height,
    AVVideoCompressionPropertiesKey: [
        AVVideoAverageBitRateKey: width * height * 3 / 2,   // ~3 Mbit/s at 1080p: YouTube re-encodes
        // anyway, and Chrome-extension uploads are capped at 10 MB a file
        AVVideoProfileLevelKey: AVVideoProfileLevelH264HighAutoLevel,
        AVVideoMaxKeyFrameIntervalKey: Int(fps),
    ],
]
let input = AVAssetWriterInput(mediaType: .video, outputSettings: settings)
input.expectsMediaDataInRealTime = false
let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: input, sourcePixelBufferAttributes: [
    kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
    kCVPixelBufferWidthKey as String: width,
    kCVPixelBufferHeightKey as String: height,
])
writer.add(input)
guard writer.startWriting() else {
    FileHandle.standardError.write("can't start writing: \(String(describing: writer.error))\n".data(using: .utf8)!)
    exit(1)
}
writer.startSession(atSourceTime: .zero)

let frameBytes = width * height * 4
let stdin = FileHandle.standardInput
var index: Int64 = 0

func readFrame() -> Data? {
    var data = Data(capacity: frameBytes)
    while data.count < frameBytes {
        let chunk = stdin.readData(ofLength: frameBytes - data.count)
        if chunk.isEmpty { return data.isEmpty ? nil : nil }
        data.append(chunk)
    }
    return data
}

while let frame = readFrame() {
    while !input.isReadyForMoreMediaData { usleep(2000) }
    var buffer: CVPixelBuffer?
    guard let pool = adaptor.pixelBufferPool,
          CVPixelBufferPoolCreatePixelBuffer(nil, pool, &buffer) == kCVReturnSuccess,
          let pb = buffer else {
        FileHandle.standardError.write("no pixel buffer\n".data(using: .utf8)!)
        exit(1)
    }
    CVPixelBufferLockBaseAddress(pb, [])
    let dst = CVPixelBufferGetBaseAddress(pb)!
    let dstRow = CVPixelBufferGetBytesPerRow(pb)
    frame.withUnsafeBytes { (src: UnsafeRawBufferPointer) in
        for y in 0..<height {
            memcpy(dst + y * dstRow, src.baseAddress! + y * width * 4, width * 4)
        }
    }
    CVPixelBufferUnlockBaseAddress(pb, [])
    if !adaptor.append(pb, withPresentationTime: CMTime(value: index, timescale: fps)) {
        FileHandle.standardError.write("append failed: \(String(describing: writer.error))\n".data(using: .utf8)!)
        exit(1)
    }
    index += 1
}

input.markAsFinished()
let done = DispatchSemaphore(value: 0)
writer.finishWriting { done.signal() }
done.wait()
if writer.status != .completed {
    FileHandle.standardError.write("finish failed: \(String(describing: writer.error))\n".data(using: .utf8)!)
    exit(1)
}
print("wrote \(outURL.path): \(index) frames, \(width)x\(height) @ \(fps) fps")
