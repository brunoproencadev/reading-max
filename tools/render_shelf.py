"""Render the six original shelf props with Blender 4.4 and Cycles.

blender -b --factory-startup -t 5 --python-exit-code 1 -P tools/render_shelf.py -- app/src/main/assets/shelf
An optional second argument selects plant or clock for a single-model render.
"""
import sys
from math import cos, pi, radians, sin, tau
from pathlib import Path
from random import Random

import bpy
from mathutils import Vector

args = sys.argv[sys.argv.index("--") + 1:]
target = Path(args[0]).resolve()
target.mkdir(parents=True, exist_ok=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
scene.cycles.samples = 40
scene.cycles.max_bounces = 5
scene.cycles.use_denoising = True
scene.render.film_transparent = True
scene.render.resolution_percentage = 100
scene.render.resolution_x = 400
scene.render.resolution_y = 480
scene.render.image_settings.file_format = "WEBP"
scene.render.image_settings.color_mode = "RGBA"
scene.render.image_settings.quality = 97
scene.world.node_tree.nodes.get("Background").inputs[0].default_value = (.46, .49, .53, 1)
scene.view_settings.view_transform = "AgX"
scene.view_settings.look = "AgX - Medium High Contrast"


def material(name, tint, metallic=0, roughness=.38, speckle=False):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes, links = mat.node_tree.nodes, mat.node_tree.links
    bsdf = nodes.get("Principled BSDF")
    bsdf.inputs["Base Color"].default_value = (*tint, 1)
    bsdf.inputs["Metallic"].default_value = metallic
    bsdf.inputs["Roughness"].default_value = roughness
    if speckle:
        noise = nodes.new("ShaderNodeTexNoise")
        noise.inputs["Scale"].default_value = 90
        ramp = nodes.new("ShaderNodeValToRGB")
        a, b = ramp.color_ramp.elements
        a.position, b.position = .31, .36
        a.color = (.13, .075, .03, 1)
        b.color = (*tint, 1)
        links.new(noise.outputs["Fac"], ramp.inputs[0])
        links.new(ramp.outputs[0], bsdf.inputs["Base Color"])
    return mat


brass = material("Brushed brass", (.86, .52, .16), .84, .26)
cream = material("Porcelain", (.94, .79, .57), roughness=.27, speckle=True)
clay = material("Stoneware", (.49, .16, .075))
green = material("Enamel", (.018, .091, .076), .36, .23)


def finish(obj, mat, bevel=0):
    obj.data.materials.append(mat)
    if bevel:
        edge = obj.modifiers.new("Soft edge", "BEVEL")
        edge.width, edge.segments = bevel, 5
        obj.modifiers.new("Weighted highlights", "WEIGHTED_NORMAL")
    return obj


def mesh(name, verts, faces, mat):
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts, [], faces)
    obj = bpy.data.objects.new(name, data)
    scene.collection.objects.link(obj)
    for face in data.polygons:
        face.use_smooth = True
    return finish(obj, mat)


def disc(location, r, depth, mat, vertical=False, bevel=.01):
    bpy.ops.mesh.primitive_cylinder_add(vertices=112, radius=r, depth=depth,
                                        location=location, rotation=(pi / 2 if vertical else 0, 0, 0))
    return finish(bpy.context.object, mat, bevel)


def ring(location, r, wire, mat, vertical=False):
    bpy.ops.mesh.primitive_torus_add(major_segments=128, minor_segments=24, major_radius=r,
                                    minor_radius=wire, location=location,
                                    rotation=(pi / 2 if vertical else 0, 0, 0))
    bpy.ops.object.shade_smooth()
    finish(bpy.context.object, mat)


def lathe(profile, mat, rib=0):
    m = 288
    verts, faces = [], []
    for i, (z, radius) in enumerate(profile):
        for j in range(m):
            theta = tau * j / m
            r = radius + rib * cos(36 * theta)
            verts.append((r * cos(theta), r * sin(theta), z))
            if i:
                a = i * m + j
                b = i * m + (j + 1) % m
                faces.append((a - m, b - m, b, a))
    mesh("Thrown ceramic", verts, faces, mat)


def tube(points, thickness, mat):
    curve = bpy.data.curves.new("Petiole", "CURVE")
    curve.dimensions = "3D"
    curve.bevel_depth, curve.bevel_resolution = thickness, 3
    spline = curve.splines.new("POLY")
    spline.points.add(len(points) - 1)
    for p, co in zip(spline.points, points):
        p.co = (*co, 1)
    obj = bpy.data.objects.new("Petiole", curve)
    scene.collection.objects.link(obj)
    finish(obj, mat)


def plant():
    soil = material("Loam", (.046, .019, .012), roughness=.9)
    leaf = [material("Jade", rgb, roughness=.41) for rgb in (
        (.036, .18, .049), (.093, .32, .064), (.031, .125, .039), (.15, .375, .073))]
    stem = material("Stem", (.10, .22, .035))
    vein = material("Vein", (.265, .405, .097))
    disc((0, 0, .047), .53, .094, clay, bevel=.038)
    ring((0, 0, .105), .51, .03, clay)
    lathe([(.09, .31), (.09, .391), (.13, .425), (.68, .531), (.785, .538),
           (.812, .525), (.8, .50), (.74, .475), (.17, .35)], cream, .008)
    ring((0, 0, .78), .527, .034, cream)
    ring((0, 0, .719), .539, .008, brass)
    disc((0, 0, .727), .488, .078, soil)
    rng = Random(47)
    for i in range(18):
        # Curved, folded leaf blades with their own stems and midribs.
        theta = radians(24 + i * 137.5)
        out = Vector((cos(theta), sin(theta), 0))
        side = Vector((-sin(theta), cos(theta), 0))
        up = Vector((0, 0, 1))
        tier = i // 6
        distance = (.435, .325, .18)[tier] + rng.uniform(-.06, .08)
        height = (.99, 1.31, 1.58)[tier] + rng.uniform(-.095, .13)
        length = rng.uniform(.47, .695)
        width = length * rng.uniform(.292, .39)
        lean = (.22, .62, 1.07)[tier] + rng.uniform(-.25, .22)
        fold = rng.uniform(-.51, .51)
        root = out * distance + up * height
        tube([out * (.065 + (distance - .065) * t * t) + up * (.73 + (height - .73) * t)
              for t in (j / 18 for j in range(19))], .013, stem)

        def blade(t, across):
            plane = sin(t * pi) ** .65 * width
            bend = sin(t * pi) * .125 + sin(lean) * length * t
            return (root + out * (cos(lean) * length * t) +
                    side * (plane * across + .043 * sin(t * pi)) +
                    up * (bend + plane * (.34 * abs(across) + across * fold)))

        vertices = [blade(j / 32, k / 6) for j in range(33) for k in range(-6, 7)]
        faces = [(a, a + 13, a + 14, a + 1) for a in range(32 * 13) if a % 13 < 12]
        mesh("Leaf", vertices, faces, leaf[(i * 3 + tier) % 4])
        tube([blade(j / 32, 0) for j in range(30)], .0043, vein)


def clock():
    ink = material("Midnight", (.012, .024, .022))
    dial = material("Opaline", (.97, .89, .694))
    red = material("Oxide", (.54, .084, .023))
    h = 1.12
    for x in (-.57, .57):
        disc((x, 0, .14), .103, .28, brass, bevel=.032)
        disc((x, 0, .045), .162, .09, green, bevel=.035)
    disc((0, 0, h), 1, .53, green, True, .113)
    ring((0, .129, h), .997, .014, brass, True)
    disc((0, -.254, h), .94, .083, brass, True, .035)
    disc((0, -.297, h), .888, .076, ink, True, .024)
    ring((0, -.342, h), .872, .037, brass, True)
    disc((0, -.307, h), .84, .07, dial, True)
    ring((0, -.344, h), .644, .004, brass, True)
    disc((0, 0, h + 1.04), .116, .117, brass, bevel=.023)
    ring((0, 0, h + 1.068), .114, .009, green)

    def bar(degrees, y, start, end, width, mat):
        angle = radians(degrees)
        dist = (start + end) / 2
        bpy.ops.mesh.primitive_cube_add(size=1, location=(sin(angle) * dist, y, h + cos(angle) * dist),
                                        rotation=(0, angle, 0))
        obj = bpy.context.object
        obj.dimensions = (width, .013, end - start)
        bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
        finish(obj, mat, .004)

    for tick in range(60):
        major = tick % 5 == 0
        bar(tick * 6, -.352, .676 if major else .753, .79, .043 if major else .009, ink if major else brass)
    bar(305, -.37, -.092, .456, .068, green)
    bar(50, -.389, -.11, .624, .047, green)
    bar(184, -.40, -.113, .709, .014, red)
    disc((0, -.42, h), .078, .06, brass, True)
    disc((0, -.456, h), .026, .014, ink, True, .004)


def studio(model, name):
    bpy.ops.object.select_all(action="SELECT")
    bpy.ops.object.delete()
    model()
    bpy.context.view_layer.update()
    vertices = [obj.matrix_world @ v.co for obj in scene.objects if obj.type == "MESH" for v in obj.data.vertices]
    bpy.ops.object.camera_add()
    cam = bpy.context.object
    scene.camera = cam
    cam.data.type = "ORTHO"
    for loc, size, power, rgb in [
        ((-3, -3, 5), 3, 440, (1, .85, .69)), ((3, -2, 3.2), 2.4, 134, (.82, .92, 1)),
        ((2, 2.5, 3.7), 2, 285, (1, .905, .65)),
    ]:
        bpy.ops.object.light_add(type="AREA", location=loc)
        light = bpy.context.object
        light.rotation_euler = (Vector((0, 0, 1)) - light.location).to_track_quat("-Z", "Y").to_euler()
        light.data.energy, light.data.size, light.data.color = power, size, rgb

    # Fit every pose above a single baseline, leaving two pixels below the feet.
    for i, angle in enumerate((-28, 0, 28)):
        yaw = radians(angle)
        direction = Vector((sin(yaw), -cos(yaw), .102)).normalized()
        view = (-direction).to_track_quat("-Z", "Y")
        projections = [view.inverted() @ v for v in vertices]
        xs, ys = [p.x for p in projections], [p.y for p in projections]
        scale = max((max(xs) - min(xs)) / 387, (max(ys) - min(ys)) / 471)
        cam.data.ortho_scale = scale * 480
        cam.rotation_euler = view.to_euler()
        cam.location = view @ Vector(((min(xs) + max(xs)) / 2, min(ys) + scale * 238, 10))
        scene.render.filepath = str(target / f"{name}-{i}.webp")
        bpy.ops.render.render(write_still=True)


for builder in (plant, clock):
    if len(args) < 2 or args[1] == builder.__name__:
        studio(builder, builder.__name__)
